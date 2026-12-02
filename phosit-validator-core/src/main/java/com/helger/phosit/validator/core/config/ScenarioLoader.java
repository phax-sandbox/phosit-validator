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
package com.helger.phosit.validator.core.config;

import java.io.UncheckedIOException;
import java.net.URI;
import java.util.List;
import java.util.function.Function;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.string.StringHelper;
import com.helger.base.string.StringImplode;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.CommonsLinkedHashMap;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.collection.commons.ICommonsOrderedMap;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.diver.api.DVRException;
import com.helger.diver.api.coord.DVRCoordinate;
import com.helger.phosit.validator.core.model.ParsedXmlSource;
import com.helger.phosit.validator.core.model.ReadResource;
import com.helger.phosit.validator.core.repo.ContentRepository;
import com.helger.phosit.validator.core.repo.EResolvingMode;
import com.helger.phosit.validator.core.repo.UriHelper;
import com.helger.phosit.validator.core.step.StepParseDocument;
import com.helger.phosit.validator.core.step.StepResult;
import com.helger.phosit.validator.scenario.ScenarioHelper;
import com.helger.phosit.validator.scenario.convert.ScenarioConverter;
import com.helger.phosit.validator.scenario.v2.Scenario2Marshaller;
import com.helger.phosit.validator.scenario.v3.AbstractCoordinateType;
import com.helger.phosit.validator.scenario.v3.AbstractScenarioType;
import com.helger.phosit.validator.scenario.v3.RepositoryType;
import com.helger.phosit.validator.scenario.v3.ResourceType;
import com.helger.phosit.validator.scenario.v3.Scenario3Marshaller;
import com.helger.phosit.validator.scenario.v3.ScenarioXmlType;
import com.helger.phosit.validator.scenario.v3.Scenarios;

/**
 * Loads a {@link ScenarioSet} from a scenario configuration of version 2 or 3. The match
 * expressions are compiled; the validation artifacts are not touched. What this version can read
 * but not apply is rejected.
 *
 * @author Andreas Penski
 */
@NotThreadSafe
public class ScenarioLoader
{
  private static final Logger LOGGER = LoggerFactory.getLogger (ScenarioLoader.class);

  private static final List <String> SUPPORTED_NAMESPACES = List.of (Scenario2Marshaller.NAMESPACE_URI,
                                                                     Scenario3Marshaller.NAMESPACE_URI);

  /**
   * A configuration in the version independent model, with the XML every scenario was written as.
   */
  private record Loaded (@NonNull Scenarios configuration, @NonNull List <byte []> declarationXML)
  {}

  private final URI m_aDefinition;
  private URI m_aRepository;
  private EResolvingMode m_eMode = EResolvingMode.STRICT_RELATIVE;
  private boolean m_bResolveInArchive;

  public ScenarioLoader (@NonNull final URI aDefinition)
  {
    ValueEnforcer.notNull (aDefinition, "Definition");
    m_aDefinition = aDefinition;
  }

  /**
   * The artifact repository; <code>null</code> (default) for the directory of the configuration.
   */
  public @NonNull ScenarioLoader repository (@Nullable final URI aRepository)
  {
    m_aRepository = aRepository;
    return this;
  }

  public @NonNull ScenarioLoader resolvingMode (@NonNull final EResolvingMode eMode)
  {
    m_eMode = eMode;
    return this;
  }

  /** Allow resolving artifacts inside a repository that lives in an archive. Off by default. */
  public @NonNull ScenarioLoader resolveInArchive (final boolean bResolveInArchive)
  {
    m_bResolveInArchive = bResolveInArchive;
    return this;
  }

  /**
   * @return the loaded configuration
   * @throws IllegalStateException
   *         if the file can not be read, is not a supported scenario configuration, can not be
   *         applied, or a match expression does not compile
   */
  public @NonNull ScenarioSet load ()
  {
    final URI aRepository = m_aRepository != null ? m_aRepository : UriHelper.resolve (m_aDefinition, ".", true);
    final Loaded aLoaded = _read ();
    final Scenarios aConfig = aLoaded.configuration ();
    LOGGER.info ("Scenario content is resolved from " + aRepository);
    _rejectWhatCanNotBeApplied (aConfig);

    final ContentRepository aDefaultRepository = new ContentRepository (aRepository, m_eMode, m_bResolveInArchive);
    final ICommonsOrderedMap <String, ContentRepository> aRepositories = new CommonsLinkedHashMap <> ();
    if (aConfig.getRepositories () != null)
      for (final RepositoryType aDeclared : aConfig.getRepositories ().getRepository ())
      {
        // A repository is a directory
        final String sLocation = aDeclared.getLocation ().endsWith ("/") ? aDeclared.getLocation ()
                                                                         : aDeclared.getLocation () + "/";
        aRepositories.put (aDeclared.getName (),
                           new ContentRepository (UriHelper.resolve (aRepository, sLocation, true),
                                                  m_eMode,
                                                  m_bResolveInArchive));
      }

    final String sDefinitionFile = m_aDefinition.toString ();
    final ICommonsList <Scenario> aScenarios = new CommonsArrayList <> ();
    for (int i = 0; i < aConfig.getScenarioXmlOrScenarioPdf ().size (); ++i)
      aScenarios.add (new Scenario ((ScenarioXmlType) aConfig.getScenarioXmlOrScenarioPdf ().get (i),
                                    aLoaded.declarationXML ().get (i),
                                    aDefaultRepository,
                                    aRepositories,
                                    sDefinitionFile));
    return new ScenarioSet (aConfig.getName (),
                            aConfig.getAuthor (),
                            aConfig.getLastModificationDate () == null ? null
                                                                       : aConfig.getLastModificationDate ().toString (),
                            sDefinitionFile,
                            aScenarios);
  }

  private @NonNull Loaded _read ()
  {
    LOGGER.info ("Loading scenarios from " + m_aDefinition);
    // The same secured parser as for the documents
    final StepResult <ParsedXmlSource> aParsed;
    try
    {
      aParsed = StepParseDocument.execute (ReadResource.of (m_aDefinition));
    }
    catch (final UncheckedIOException ex)
    {
      throw new IllegalStateException ("Error reading definition file", ex);
    }
    if (!aParsed.isSuccess ())
      throw new IllegalStateException ("Can not load scenarios from " +
                                       m_aDefinition +
                                       " due to " +
                                       aParsed.detections ().getAll ());

    final Document aDocument = aParsed.value ().document ();
    final String sNamespaceURI = aDocument.getDocumentElement ().getNamespaceURI ();
    if (sNamespaceURI == null || !SUPPORTED_NAMESPACES.contains (sNamespaceURI))
      throw new IllegalStateException ("Specified scenario configuration " +
                                       m_aDefinition +
                                       " is not supported.\nThis version supports definitions of " +
                                       SUPPORTED_NAMESPACES);

    final ErrorList aErrors = new ErrorList ();
    Loaded ret = null;
    if (Scenario3Marshaller.NAMESPACE_URI.equals (sNamespaceURI))
    {
      final Scenario3Marshaller aMarshaller = new Scenario3Marshaller ();
      aMarshaller.setCollectErrors (aErrors);
      final Scenarios aV3 = aMarshaller.read (aDocument);
      if (aV3 != null)
        ret = new Loaded (aV3, _serialize (aV3.getScenarioXmlOrScenarioPdf (), x -> _serialize (x)));
    }
    else
    {
      final Scenario2Marshaller aMarshaller = new Scenario2Marshaller ();
      aMarshaller.setCollectErrors (aErrors);
      final var aV2 = aMarshaller.read (aDocument);
      if (aV2 != null && aErrors.containsNoError ())
        ret = new Loaded (ScenarioConverter.toVersion3 (aV2), _serialize (aV2.getScenario (), Scenario::getAsBytes));
    }
    if (ret == null || aErrors.containsAtLeastOneError ())
      throw new IllegalStateException ("Can not load scenarios from " +
                                       m_aDefinition +
                                       " due to " +
                                       StringImplode.getImplodedMapped ("\n",
                                                                        aErrors,
                                                                        x -> x.getAsStringLocaleIndepdent ()));
    return ret;
  }

  private static <T> @NonNull List <byte []> _serialize (@NonNull final List <T> aScenarios,
                                                         @NonNull final Function <T, byte []> aSerializer)
  {
    return aScenarios.stream ().map (aSerializer).toList ();
  }

  private static byte @Nullable [] _serialize (@NonNull final AbstractScenarioType aScenario)
  {
    // A PDF scenario is rejected later
    return aScenario instanceof final ScenarioXmlType aXML ? Scenario.getAsBytes (aXML) : new byte [0];
  }

  /**
   * Refuses a PDF scenario, a configuration with a validity date, resources that can not be
   * resolved by their location, pseudo versions and coordinates naming more than one thing.
   */
  private static void _rejectWhatCanNotBeApplied (@NonNull final Scenarios aConfig)
  {
    if (aConfig.getValidFromDate () != null)
      throw new IllegalStateException ("The configuration '" +
                                       aConfig.getName () +
                                       "' is valid from " +
                                       aConfig.getValidFromDate () +
                                       ". This version applies a configuration as soon as it is loaded and does" +
                                       " not choose between configurations by date, so it can not honour that");
    final ICommonsMap <String, String> aScenarioByCoordinate = new CommonsHashMap <> ();
    final ICommonsMap <String, String> aArtifactByCoordinate = new CommonsHashMap <> ();
    for (final AbstractScenarioType aAbstract : aConfig.getScenarioXmlOrScenarioPdf ())
    {
      if (!(aAbstract instanceof final ScenarioXmlType aScenario))
        throw new IllegalStateException ("The scenario '" +
                                         aAbstract.getName () +
                                         "' validates a PDF document, which this version does not support. Remove it" +
                                         " from the configuration or validate the embedded XML document with the" +
                                         " scenario it refers to");
      final String sScenarioID = _checkCoordinate (aScenario, "The scenario '" + aScenario.getName () + "'");
      if (sScenarioID != null)
      {
        final String sOther = aScenarioByCoordinate.putIfAbsent (sScenarioID, aScenario.getName ());
        if (sOther != null)
          throw new IllegalStateException ("The scenarios '" +
                                           sOther +
                                           "' and '" +
                                           aScenario.getName () +
                                           "' both declare the coordinate '" +
                                           sScenarioID +
                                           "'. The report names a scenario by its coordinate, so it could not say" +
                                           " which of them was applied");
      }
      for (final ResourceType aResource : ScenarioHelper.getAllResources (aScenario))
      {
        final String sWhat = "The resource '" + aResource.getName () + "' of scenario '" + aScenario.getName () + "'";
        final RepositoryType aRepository = ScenarioHelper.findRepository (aConfig, aResource);
        if (StringHelper.isNotEmpty (aResource.getRepository ()) && aRepository == null)
          throw new IllegalStateException (sWhat +
                                           " names the repository '" +
                                           aResource.getRepository () +
                                           "', which the configuration does not declare");
        if (StringHelper.isNotEmpty (aResource.getAbsoluteLocation ()))
          throw new IllegalStateException (sWhat +
                                           " has an absolute location. This version resolves every artifact inside a" +
                                           " repository, so it can not honour that yet");
        if (StringHelper.isEmpty (aResource.getLocation ()))
          throw new IllegalStateException (sWhat +
                                           " has no location. Retrieving an artifact by its coordinate alone needs a" +
                                           " repository that serves coordinates, which this version does not have");
        final String sID = _checkCoordinate (aResource, sWhat);
        if (sID != null)
        {
          final String sArtifact = (aRepository == null ? "" : aRepository.getName () + ":") + aResource.getLocation ();
          final String sOther = aArtifactByCoordinate.putIfAbsent (sID, sArtifact);
          if (sOther != null && !sOther.equals (sArtifact))
            throw new IllegalStateException ("The coordinate '" +
                                             sID +
                                             "' is declared for both '" +
                                             sOther +
                                             "' and '" +
                                             sArtifact +
                                             "'. A coordinate names one artifact, and the report names the artifact" +
                                             " by it");
        }
      }
    }
  }

  /**
   * A concrete version that is no DVR version is used as written; a pseudo version identifies
   * nothing.
   */
  private static @Nullable String _checkCoordinate (@NonNull final AbstractCoordinateType aObj,
                                                    @NonNull final String sWhat)
  {
    final String ret = ScenarioHelper.getCoordinateID (aObj);
    if (ret != null)
    {
      final DVRCoordinate aCoordinate;
      try
      {
        aCoordinate = DVRCoordinate.parseOrThrow (ret);
      }
      catch (final DVRException | IllegalArgumentException ex)
      {
        LOGGER.warn (sWhat +
                     " declares the coordinate '" +
                     ret +
                     "', which is used as it is written but is no DVR coordinate: " +
                     ex.getMessage ());
        return ret;
      }
      if (aCoordinate.getVersionObj ().isPseudoVersion ())
        throw new IllegalStateException (sWhat +
                                         " declares the coordinate '" +
                                         ret +
                                         "' with the pseudo version '" +
                                         aObj.getVersion () +
                                         "'. A coordinate names the exact version the configuration was written for," +
                                         " and this version retrieves no artifact by its coordinate, so nothing could" +
                                         " turn the pseudo version into one");
    }
    return ret;
  }
}
