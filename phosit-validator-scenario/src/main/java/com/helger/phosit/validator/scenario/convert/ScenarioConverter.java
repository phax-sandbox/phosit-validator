/*
 * Copyright (C) 2026 Philip Helger (www.helger.com)
 * philip[at]helger[dot]com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.helger.phosit.validator.scenario.convert;

import java.io.Serializable;
import java.util.List;
import java.util.regex.Pattern;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.string.StringHelper;
import com.helger.diagnostics.error.SingleError;
import com.helger.diagnostics.error.SingleErrorBuilder;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.diver.api.DVRException;
import com.helger.diver.api.coord.DVRCoordinate;
import com.helger.phosit.validator.scenario.ScenarioHelper;
import com.helger.phosit.validator.scenario.v2.CustomErrorLevel;
import com.helger.phosit.validator.scenario.v2.NamespaceType;
import com.helger.phosit.validator.scenario.v2.ResourceType;
import com.helger.phosit.validator.scenario.v2.ScenarioType;
import com.helger.phosit.validator.scenario.v2.Scenarios;
import com.helger.phosit.validator.scenario.v2.ValidateWithSchematron;
import com.helger.phosit.validator.scenario.v2.ValidateWithXmlSchema;
import com.helger.phosit.validator.scenario.v3.AbstractCoordinateType;
import com.helger.phosit.validator.scenario.v3.AbstractScenarioType;
import com.helger.phosit.validator.scenario.v3.CustomErrorLevelType;
import com.helger.phosit.validator.scenario.v3.DescriptionListType;
import com.helger.phosit.validator.scenario.v3.DescriptionType;
import com.helger.phosit.validator.scenario.v3.ObjectFactory;
import com.helger.phosit.validator.scenario.v3.ScenarioXmlType;
import com.helger.phosit.validator.scenario.v3.ValidateWithSchematronType;
import com.helger.phosit.validator.scenario.v3.ValidateWithXmlSchemaType;

import jakarta.xml.bind.JAXBElement;

/**
 * Converts between the JAXB models of scenario configuration version 2 and 3. Converting to version 3 is lossless, but
 * a version 2 configuration may lack the coordinates version 3 requires, see
 * {@link #checkVersion3(com.helger.phosit.validator.scenario.v3.Scenarios, ErrorList)}. Converting to version 2 reports
 * every value that is dropped or missing.
 *
 * @author Philip Helger
 */
@Immutable
public final class ScenarioConverter
{
  /** The value space of the <code>id</code> attribute of version 2, mirroring its XML Schema. */
  private static final Pattern COORDINATE_ID_V2 = Pattern.compile ("[a-zA-Z0-9_.-]{1,64}(:[a-zA-Z0-9_.-]{1,64}){2,3}");

  private ScenarioConverter ()
  {}

  private static void _add (@NonNull final ErrorList aErrors,
                            @NonNull final SingleErrorBuilder aBuilder,
                            @NonNull final String sText)
  {
    aErrors.add (aBuilder.errorText (sText).build ());
  }

  private static void _error (@NonNull final ErrorList aErrors, @NonNull final String sText)
  {
    _add (aErrors, SingleError.builderError (), sText);
  }

  private static void _warn (@NonNull final ErrorList aErrors, @NonNull final String sText)
  {
    _add (aErrors, SingleError.builderWarn (), sText);
  }

  private static void _info (@NonNull final ErrorList aErrors, @NonNull final String sText)
  {
    _add (aErrors, SingleError.builderInfo (), sText);
  }

  // ---------- version 2 to version 3 ----------

  private static @Nullable DescriptionType
                 _toVersion3 (final com.helger.phosit.validator.scenario.v2.@Nullable DescriptionType aSrc)
  {
    if (aSrc == null)
      return null;
    final ObjectFactory aOF = new ObjectFactory ();
    final DescriptionType ret = new DescriptionType ();
    for (final JAXBElement <?> aElement : aSrc.getPOrOlOrUl ())
      switch (aElement.getValue ())
      {
        case final com.helger.phosit.validator.scenario.v2.DescriptionType.Ol aOl when !aOl.getLi ().isEmpty () ->
          ret.getContent ().add (aOF.createDescriptionTypeOl (_createList (aOl.getLi ())));
        case final com.helger.phosit.validator.scenario.v2.DescriptionType.Ul aUl when !aUl.getLi ().isEmpty () ->
          ret.getContent ().add (aOF.createDescriptionTypeUl (_createList (aUl.getLi ())));
        case final String sText when StringHelper.isNotEmpty (sText.strip ()) ->
          ret.getContent ().add (aOF.createDescriptionTypeP (sText));
        default ->
        {
          // Empty content
        }
      }
    return ret.getContent ().isEmpty () ? null : ret;
  }

  private static @NonNull DescriptionListType _createList (@NonNull final List <String> aItems)
  {
    final DescriptionListType ret = new DescriptionListType ();
    ret.getLi ().addAll (aItems);
    return ret;
  }

  private static com.helger.phosit.validator.scenario.v3.@NonNull ResourceType
                 _toVersion3 (@NonNull final ResourceType aSrc)
  {
    final var ret = new com.helger.phosit.validator.scenario.v3.ResourceType ();
    ScenarioHelper.setCoordinateID (ret, aSrc.getId ());
    ret.setName (aSrc.getName ());
    ret.setLocation (aSrc.getLocation ());
    return ret;
  }

  public static @NonNull ScenarioXmlType toVersion3 (@NonNull final ScenarioType aSrc)
  {
    ValueEnforcer.notNull (aSrc, "Scenario");
    final ScenarioXmlType ret = new ScenarioXmlType ();
    ScenarioHelper.setCoordinateID (ret, aSrc.getId ());
    ret.setName (aSrc.getName ());
    ret.setDescription (_toVersion3 (aSrc.getDescription ()));
    for (final NamespaceType aNS : aSrc.getNamespace ())
    {
      final var aDst = new com.helger.phosit.validator.scenario.v3.NamespaceType ();
      aDst.setPrefix (aNS.getPrefix ());
      aDst.setValue (aNS.getValue ());
      ret.addNamespace (aDst);
    }
    ret.setMatch (StringHelper.getNotEmpty (aSrc.getMatch (), (String) null));
    if (aSrc.getValidateWithXmlSchema () != null && !aSrc.getValidateWithXmlSchema ().getResource ().isEmpty ())
    {
      final ValidateWithXmlSchemaType aDst = new ValidateWithXmlSchemaType ();
      for (final ResourceType aResource : aSrc.getValidateWithXmlSchema ().getResource ())
        aDst.addResource (_toVersion3 (aResource));
      ret.setValidateWithXmlSchema (aDst);
    }
    for (final ValidateWithSchematron aSchematron : aSrc.getValidateWithSchematron ())
    {
      final ValidateWithSchematronType aDst = new ValidateWithSchematronType ();
      aDst.setResource (_toVersion3 (aSchematron.getResource ()));
      // Only write the attribute if it differs from the default
      if (aSchematron.isPsvi ())
        aDst.setPsvi (Boolean.TRUE);
      aDst.setCompiler (StringHelper.getNotEmpty (aSchematron.getCompiler (), (String) null));
      for (final CustomErrorLevel aLevel : aSchematron.getCustomLevel ())
      {
        final CustomErrorLevelType aDstLevel = new CustomErrorLevelType ();
        aDstLevel.setLevel (com.helger.phosit.validator.scenario.v3.ErrorLevelType.fromValue (aLevel.getLevel ()
                                                                                                    .value ()));
        aDstLevel.getRules ().addAll (aLevel.getValue ());
        aDst.addCustomLevel (aDstLevel);
      }
      ret.addValidateWithSchematron (aDst);
    }
    ret.setAcceptMatch (StringHelper.getNotEmpty (aSrc.getAcceptMatch (), (String) null));
    return ret;
  }

  public static com.helger.phosit.validator.scenario.v3.@NonNull Scenarios toVersion3 (@NonNull final Scenarios aSrc)
  {
    ValueEnforcer.notNull (aSrc, "Scenarios");
    final var ret = new com.helger.phosit.validator.scenario.v3.Scenarios ();
    ret.setName (aSrc.getName ());
    ret.setAuthor (aSrc.getAuthor ());
    ret.setLastModificationDate (aSrc.getDate ());
    ret.setFrameworkVersion (aSrc.getFrameworkVersion ());
    ret.setDescription (_toVersion3 (aSrc.getDescription ()));
    for (final ScenarioType aScenario : aSrc.getScenario ())
      ret.getScenarioXmlOrScenarioPdf ().add (toVersion3 (aScenario));
    return ret;
  }

  private static void _checkCoordinate (@NonNull final AbstractCoordinateType aObj,
                                        @NonNull final String sWhat,
                                        @NonNull final ErrorList aErrors)
  {
    final String sID = ScenarioHelper.getCoordinateID (aObj);
    if (sID == null)
      _error (aErrors, sWhat + " has no DVR coordinate, but scenario version 3 requires it");
    else
      try
      {
        DVRCoordinate.parseOrThrow (sID);
      }
      catch (final DVRException | IllegalArgumentException ex)
      {
        _warn (aErrors,
               sWhat +
                        " uses the DVR coordinate '" +
                        sID +
                        "' which is written as it is, but which can not be parsed: " +
                        ex.getMessage ());
      }
  }

  /**
   * Collect everything that keeps a configuration from being a valid version 3 configuration, with messages that are
   * more helpful than the ones of the XML Schema. Coordinates that are no DVR coordinates are reported as warnings.
   */
  public static void checkVersion3 (final com.helger.phosit.validator.scenario.v3.@NonNull Scenarios aScenarios,
                                    @NonNull final ErrorList aErrors)
  {
    ValueEnforcer.notNull (aScenarios, "Scenarios");
    ValueEnforcer.notNull (aErrors, "Errors");
    if (aScenarios.getLastModificationDate () == null)
      _error (aErrors, "The configuration has no last modification date, but scenario version 3 requires it");
    for (final AbstractScenarioType aScenario : aScenarios.getScenarioXmlOrScenarioPdf ())
    {
      if (aScenario instanceof final ScenarioXmlType aXml)
        for (final var aResource : ScenarioHelper.getAllResources (aXml))
        {
          final String sWhat = "The resource '" + aResource.getName () + "'";
          _checkCoordinate (aResource, sWhat, aErrors);
          if (StringHelper.isNotEmpty (aResource.getAbsoluteLocation ()) &&
              (StringHelper.isNotEmpty (aResource.getRepository ()) ||
               StringHelper.isNotEmpty (aResource.getLocation ())))
            _error (aErrors,
                    sWhat + " has an absolute location and may therefore name neither a repository nor a location");
        }
      _checkCoordinate (aScenario, "The scenario '" + aScenario.getName () + "'", aErrors);
    }
    if (aScenarios.getScenarioXmlOrScenarioPdf ().isEmpty ())
      _error (aErrors, "The configuration has no scenario, but scenario version 3 requires at least one");
  }

  // ---------- version 3 to version 2 ----------

  private static com.helger.phosit.validator.scenario.v2.@Nullable DescriptionType
                 _toVersion2 (@Nullable final DescriptionType aSrc)
  {
    if (aSrc == null)
      return null;
    final var aOF = new com.helger.phosit.validator.scenario.v2.ObjectFactory ();
    final var ret = new com.helger.phosit.validator.scenario.v2.DescriptionType ();
    for (final Serializable aContent : aSrc.getContent ())
    {
      if (aContent instanceof final String sText)
      {
        // Version 2 has no free text, so it becomes a paragraph
        if (StringHelper.isNotEmpty (sText.strip ()))
          ret.getPOrOlOrUl ().add (aOF.createDescriptionTypeP (sText.strip ()));
      }
      else
        if (aContent instanceof final JAXBElement <?> aElement)
          switch (aElement.getValue ())
          {
            case final DescriptionListType aList when !aList.getLi ().isEmpty () ->
            {
              if ("ol".equals (aElement.getName ().getLocalPart ()))
              {
                final var aOl = new com.helger.phosit.validator.scenario.v2.DescriptionType.Ol ();
                aOl.getLi ().addAll (aList.getLi ());
                ret.getPOrOlOrUl ().add (aOF.createDescriptionTypeOl (aOl));
              }
              else
              {
                final var aUl = new com.helger.phosit.validator.scenario.v2.DescriptionType.Ul ();
                aUl.getLi ().addAll (aList.getLi ());
                ret.getPOrOlOrUl ().add (aOF.createDescriptionTypeUl (aUl));
              }
            }
            case final String sText when StringHelper.isNotEmpty (sText.strip ()) ->
              ret.getPOrOlOrUl ().add (aOF.createDescriptionTypeP (sText));
            default ->
            {
              // Empty content
            }
          }
    }
    return ret.getPOrOlOrUl ().isEmpty () ? null : ret;
  }

  private static @Nullable String _getVersion2ID (@NonNull final AbstractCoordinateType aSrc,
                                                  @NonNull final ErrorList aErrors)
  {
    final String sID = ScenarioHelper.getCoordinateID (aSrc);
    if (sID == null || COORDINATE_ID_V2.matcher (sID).matches ())
      return sID;
    _info (aErrors,
           "Dropping the DVR coordinate '" +
                    sID +
                    "', because its parts do not fit the id attribute of scenario version 2");
    return null;
  }

  private static @NonNull ResourceType
                 _toVersion2 (final com.helger.phosit.validator.scenario.v3.@NonNull ResourceType aSrc,
                              @NonNull final ErrorList aErrors)
  {
    final ResourceType ret = new ResourceType ();
    ret.setName (aSrc.getName ());
    if (StringHelper.isNotEmpty (aSrc.getLocation ()))
      ret.setLocation (aSrc.getLocation ());
    else
      _error (aErrors, "The resource '" + aSrc.getName () + "' has no location, but scenario version 2 requires it");
    ret.setId (_getVersion2ID (aSrc, aErrors));
    return ret;
  }

  public static @NonNull ScenarioType toVersion2 (@NonNull final ScenarioXmlType aSrc, @NonNull final ErrorList aErrors)
  {
    ValueEnforcer.notNull (aSrc, "Scenario");
    ValueEnforcer.notNull (aErrors, "Errors");
    final ScenarioType ret = new ScenarioType ();
    ret.setName (aSrc.getName ());
    ret.setDescription (_toVersion2 (aSrc.getDescription ()));
    for (final var aNS : aSrc.getNamespace ())
    {
      final NamespaceType aDst = new NamespaceType ();
      aDst.setPrefix (aNS.getPrefix ());
      aDst.setValue (aNS.getValue ());
      ret.addNamespace (aDst);
    }
    ret.setMatch (StringHelper.getNotEmpty (aSrc.getMatch (), (String) null));
    if (aSrc.getValidateWithXmlSchema () != null && !aSrc.getValidateWithXmlSchema ().getResource ().isEmpty ())
    {
      final ValidateWithXmlSchema aDst = new ValidateWithXmlSchema ();
      for (final var aResource : aSrc.getValidateWithXmlSchema ().getResource ())
        aDst.addResource (_toVersion2 (aResource, aErrors));
      ret.setValidateWithXmlSchema (aDst);
    }
    for (final ValidateWithSchematronType aSchematron : aSrc.getValidateWithSchematron ())
    {
      final ValidateWithSchematron aDst = new ValidateWithSchematron ();
      aDst.setResource (_toVersion2 (aSchematron.getResource (), aErrors));
      if (aSchematron.isPsvi ())
        aDst.setPsvi (Boolean.TRUE);
      aDst.setCompiler (StringHelper.getNotEmpty (aSchematron.getCompiler (), (String) null));
      for (final CustomErrorLevelType aLevel : aSchematron.getCustomLevel ())
      {
        if (StringHelper.isNotEmpty (aLevel.getDescription ()))
          _warn (aErrors,
                 "Dropping the description of a custom level of scenario '" +
                          aSrc.getName () +
                          "', because only scenario configuration version 3 can express it");
        final CustomErrorLevel aDstLevel = new CustomErrorLevel ();
        aDstLevel.setLevel (com.helger.phosit.validator.scenario.v2.ErrorLevelType.fromValue (aLevel.getLevel ()
                                                                                                    .value ()));
        aDstLevel.getValue ().addAll (aLevel.getRules ());
        aDst.addCustomLevel (aDstLevel);
      }
      ret.addValidateWithSchematron (aDst);
    }
    ret.setAcceptMatch (StringHelper.getNotEmpty (aSrc.getAcceptMatch (), (String) null));
    ret.setId (_getVersion2ID (aSrc, aErrors));
    return ret;
  }

  /**
   * @return The version 2 configuration. It is only guaranteed to be schema valid if no error was collected.
   */
  public static @NonNull Scenarios toVersion2 (final com.helger.phosit.validator.scenario.v3.@NonNull Scenarios aSrc,
                                               @NonNull final ErrorList aErrors)
  {
    ValueEnforcer.notNull (aSrc, "Scenarios");
    ValueEnforcer.notNull (aErrors, "Errors");
    final Scenarios ret = new Scenarios ();
    ret.setName (aSrc.getName ());
    ret.setAuthor (aSrc.getAuthor ());
    ret.setDate (aSrc.getLastModificationDate ());
    if (aSrc.getLastModificationDate () == null)
      _error (aErrors, "The configuration has no last modification date, but scenario version 2 requires it");
    if (StringHelper.isNotEmpty (aSrc.getFrameworkVersion ()))
      ret.setFrameworkVersion (aSrc.getFrameworkVersion ());
    else
      _error (aErrors, "The configuration has no framework version, but scenario version 2 requires it");
    ret.setDescription (_toVersion2 (aSrc.getDescription ()));
    if (ret.getDescription () == null)
      _error (aErrors, "The configuration has no description, but scenario version 2 requires a non-empty one");
    if (aSrc.getValidFromDate () != null)
      _info (aErrors,
             "Dropping the valid from date '" +
                      aSrc.getValidFromDate () +
                      "', because scenario version 2 can not express it");
    for (final AbstractScenarioType aScenario : aSrc.getScenarioXmlOrScenarioPdf ())
      if (aScenario instanceof final ScenarioXmlType aXml)
        ret.addScenario (toVersion2 (aXml, aErrors));
      else
        _warn (aErrors,
               "Dropping the pdf scenario '" +
                        aScenario.getName () +
                        "', because scenario version 2 only supports xml scenarios");
    if (ret.getScenario ().isEmpty ())
      _error (aErrors, "The configuration has no XML scenario, but scenario version 2 requires at least one");
    return ret;
  }
}
