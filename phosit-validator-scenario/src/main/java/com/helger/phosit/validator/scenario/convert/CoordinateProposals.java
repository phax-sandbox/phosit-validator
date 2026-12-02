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

import java.util.Locale;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.string.StringHelper;
import com.helger.cache.regex.RegExHelper;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.CommonsHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.collection.commons.ICommonsSet;
import com.helger.diver.api.coord.DVRCoordinate;
import com.helger.phosit.validator.scenario.ScenarioHelper;
import com.helger.phosit.validator.scenario.v3.AbstractScenarioType;
import com.helger.phosit.validator.scenario.v3.ResourceType;
import com.helger.phosit.validator.scenario.v3.ScenarioXmlType;
import com.helger.phosit.validator.scenario.v3.Scenarios;

/**
 * Proposes the coordinates a configuration is missing for version 3. The artifact ID is derived from the name of the
 * scenario, respectively the file name of the resource. Group ID and version belong to the publisher and are passed in.
 *
 * @author Andreas Schmitz
 */
@Immutable
public final class CoordinateProposals
{
  private static final String PART_REGEX = "[a-zA-Z0-9_\\-.]+";

  private CoordinateProposals ()
  {}

  /** @return One proposal per scenario and per artifact without coordinate, in configuration order. */
  @ReturnsMutableCopy
  public static @NonNull ICommonsList <CoordinateProposal> propose (@NonNull final Scenarios aScenarios,
                                                                    @NonNull @Nonempty final String sGroupID,
                                                                    @NonNull @Nonempty final String sVersion)
  {
    return _walk (aScenarios, sGroupID, sVersion, false);
  }

  /** Like {@link #propose(Scenarios, String, String)}, but also sets the proposed coordinates. */
  @ReturnsMutableCopy
  public static @NonNull ICommonsList <CoordinateProposal> apply (@NonNull final Scenarios aScenarios,
                                                                  @NonNull @Nonempty final String sGroupID,
                                                                  @NonNull @Nonempty final String sVersion)
  {
    return _walk (aScenarios, sGroupID, sVersion, true);
  }

  private static @NonNull ICommonsList <ResourceType> _resourcesOf (@NonNull final AbstractScenarioType aScenario)
  {
    return aScenario instanceof final ScenarioXmlType aXml ? ScenarioHelper.getAllResources (aXml)
                                                           : new CommonsArrayList <> ();
  }

  private static @NonNull ICommonsList <CoordinateProposal> _walk (@NonNull final Scenarios aScenarios,
                                                                   @NonNull final String sGroupID,
                                                                   @NonNull final String sVersion,
                                                                   final boolean bSet)
  {
    ValueEnforcer.notNull (aScenarios, "Scenarios");
    _requirePart (sGroupID, "Group id");
    _requirePart (sVersion, "Version");

    // A coordinate identifies, so no two artifacts may get the same one, and one artifact may not get two
    final ICommonsSet <String> aTaken = new CommonsHashSet <> ();
    final ICommonsMap <String, String> aByArtifact = new CommonsHashMap <> ();
    for (final AbstractScenarioType aScenario : aScenarios.getScenarioXmlOrScenarioPdf ())
    {
      if (ScenarioHelper.getCoordinateID (aScenario) != null)
        aTaken.add (aScenario.getArtifactId ());
      for (final ResourceType aResource : _resourcesOf (aScenario))
      {
        final String sID = ScenarioHelper.getCoordinateID (aResource);
        if (sID != null)
        {
          aTaken.add (aResource.getArtifactId ());
          if (StringHelper.isNotEmpty (aResource.getLocation ()))
            aByArtifact.put (_keyOf (aResource), sID);
        }
      }
    }

    final ICommonsList <CoordinateProposal> ret = new CommonsArrayList <> ();
    for (final AbstractScenarioType aScenario : aScenarios.getScenarioXmlOrScenarioPdf ())
    {
      if (ScenarioHelper.getCoordinateID (aScenario) == null)
      {
        final String sID = DVRCoordinate.getAsSingleID (sGroupID,
                                                        _unique (_part (aScenario.getName ()), aTaken),
                                                        sVersion,
                                                        null);
        ret.add (new CoordinateProposal ("the scenario '" + aScenario.getName () + "'", sID));
        if (bSet)
          ScenarioHelper.setCoordinateID (aScenario, sID);
      }
      for (final ResourceType aResource : _resourcesOf (aScenario))
      {
        if (ScenarioHelper.getCoordinateID (aResource) != null)
          continue;

        // The same file is the same artifact, however many scenarios validate with it
        final boolean bHasLocation = StringHelper.isNotEmpty (aResource.getLocation ());
        String sID = bHasLocation ? aByArtifact.get (_keyOf (aResource)) : null;
        if (sID == null)
        {
          sID = DVRCoordinate.getAsSingleID (sGroupID, _unique (_artifactIDOf (aResource), aTaken), sVersion, null);
          ret.add (new CoordinateProposal (bHasLocation ? "the artifact '" + aResource.getLocation () + "'"
                                                        : "the resource '" +
                                                          aResource.getName () +
                                                          "' of the scenario '" +
                                                          aScenario.getName () +
                                                          "'",
                                           sID));
          if (bHasLocation)
            aByArtifact.put (_keyOf (aResource), sID);
        }
        if (bSet)
          ScenarioHelper.setCoordinateID (aResource, sID);
      }
    }
    return ret;
  }

  private static @NonNull String _keyOf (@NonNull final ResourceType aResource)
  {
    return StringHelper.getNotNull (aResource.getRepository ()) + "/" + aResource.getLocation ();
  }

  private static @NonNull String _unique (@NonNull final String sArtifactID, @NonNull final ICommonsSet <String> aTaken)
  {
    String ret = sArtifactID;
    for (int i = 2; !aTaken.add (ret); ++i)
      ret = sArtifactID + "-" + i;
    return ret;
  }

  /** The file name with the extension kept as a suffix, or the display name if there is no location. */
  private static @NonNull String _artifactIDOf (@NonNull final ResourceType aResource)
  {
    final String sLocation = aResource.getLocation ();
    if (StringHelper.isEmpty (sLocation))
      return _part (aResource.getName ());
    return _part (sLocation.substring (sLocation.lastIndexOf ('/') + 1).replace ('.', '-'));
  }

  /** Reduce a name to the characters of a coordinate part, lower case. */
  private static @NonNull String _part (@NonNull final String sName)
  {
    // Every other character becomes a hyphen, repeated and trailing replacements are dropped
    final StringBuilder aSB = new StringBuilder (sName.length ());
    for (final char c : sName.toLowerCase (Locale.ROOT).toCharArray ())
      if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-' || c == '.')
        aSB.append (c);
      else
        if (!aSB.isEmpty () && aSB.charAt (aSB.length () - 1) != '-')
          aSB.append ('-');
    while (!aSB.isEmpty () && aSB.charAt (aSB.length () - 1) == '-')
      aSB.setLength (aSB.length () - 1);
    return aSB.isEmpty () ? "unnamed" : aSB.toString ();
  }

  private static void _requirePart (@NonNull final String sValue, @NonNull final String sWhat)
  {
    ValueEnforcer.notEmpty (sValue, sWhat);
    if (!RegExHelper.stringMatchesPattern (PART_REGEX, sValue))
      throw new IllegalArgumentException (sWhat + " '" + sValue + "' is not a valid coordinate part");
  }
}
