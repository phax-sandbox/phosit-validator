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
package com.helger.phosit.validator.core.step;

import java.util.List;

import org.conformatron.api.model.action.CTStepResult;
import org.conformatron.api.model.detection.CTDetection;
import org.conformatron.api.model.detection.CTStandardSeverity;
import org.conformatron.api.model.source.CTParsedValidationSourceXML;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.phosit.validator.core.config.Scenario;
import com.helger.phosit.validator.core.config.ScenarioMatch;
import com.helger.phosit.validator.core.model.Detection;
import com.helger.phosit.validator.core.model.DetectionList;
import com.helger.phosit.validator.core.model.DetectionLocation;
import com.helger.phosit.validator.core.xml.XMLSecurity;

import net.sf.saxon.s9api.SaxonApiException;
import net.sf.saxon.s9api.XdmNode;

/**
 * Step 3, detect-scenarios: all scenarios applying to the document, either the one named by the
 * caller or those whose match expression is true plus the unconditional ones. A match expression
 * that can not be evaluated cancels the run.
 *
 * @author Andreas Schmitz
 */
@Immutable
public final class StepDetectScenarios
{
  public static final String CODE_SCENARIO_MATCHED = "scenario-matched";
  public static final String CODE_SCENARIO_USER_SELECTED = "scenario-user-selected";
  public static final String CODE_NO_SCENARIO_MATCHED = "no-scenario-matched";
  public static final String CODE_SCENARIO_UNKNOWN_ID = "scenario-unknown-id";
  public static final String CODE_SCENARIO_MATCH_ERROR = "scenario-match-error";

  private static final Logger LOGGER = LoggerFactory.getLogger (StepDetectScenarios.class);

  private StepDetectScenarios ()
  {}

  static @NonNull CTDetection aboutScenario (@NonNull final ScenarioMatch aMatch,
                                             @NonNull final String sCode,
                                             @NonNull final String sText,
                                             final byte @Nullable [] aEmbeddedXML)
  {
    final String sFile = aMatch.getScenario ().getDefinitionFile ();
    final DetectionLocation aLocation = new DetectionLocation (aMatch.getParsedSource ().getSource ().getName (),
                                                               0,
                                                               0,
                                                               aMatch.getConfigurationLocation (),
                                                               sFile);
    return Detection.builder (CTStandardSeverity.NONE, sCode, aLocation, sText)
                    .attribute (Detection.ATTR_SCENARIO_ID, aMatch.getScenarioID ())
                    .embedding (aEmbeddedXML)
                    .build ();
  }

  private static @NonNull StepResult <ICommonsList <ScenarioMatch>> _failure (@NonNull final List <CTDetection> aErrors)
  {
    return new StepResult <> (CTStepResult.FAILURE, new CommonsArrayList <> (), new DetectionList (aErrors));
  }

  /**
   * @param aScenarios
   *        all configured scenarios
   * @param aParsedSource
   *        the parsed document
   * @param sRequestedID
   *        name or coordinate of the scenario to use, or <code>null</code> to detect
   * @return the matches
   */
  public static @NonNull StepResult <ICommonsList <ScenarioMatch>> execute (@NonNull @Nonempty final List <Scenario> aScenarios,
                                                                            @NonNull final CTParsedValidationSourceXML aParsedSource,
                                                                            @Nullable final String sRequestedID)
  {
    ValueEnforcer.notEmpty (aScenarios, "Scenarios");
    ValueEnforcer.notNull (aParsedSource.getAsDom (), "ParsedSource.DOM");
    final String sResourceID = aParsedSource.getSource ().getName ();

    if (sRequestedID != null)
    {
      final Scenario aScenario = aScenarios.stream ()
                                           .filter (x -> sRequestedID.equals (x.getName ()) ||
                                                         sRequestedID.equals (x.getDeclaredID ()))
                                           .findFirst ()
                                           .orElse (null);
      if (aScenario == null)
        return _failure (List.of (Detection.error (CODE_SCENARIO_UNKNOWN_ID,
                                                   sResourceID,
                                                   "Requested scenario '" + sRequestedID + "' is not configured")
                                           .build ()));
      final ScenarioMatch aMatch = new ScenarioMatch (aScenario, true, aParsedSource);
      return new StepResult <> (CTStepResult.SUCCESS,
                                new CommonsArrayList <> (aMatch),
                                DetectionList.of (aboutScenario (aMatch,
                                                                 CODE_SCENARIO_USER_SELECTED,
                                                                 "Scenario '" +
                                                                                              aScenario.getName () +
                                                                                              "' fixed by user input",
                                                                 null)));
    }

    final XdmNode aDocument = XMLSecurity.getProcessor ().newDocumentBuilder ().wrap (aParsedSource.getAsDom ());
    final ICommonsList <ScenarioMatch> aMatches = new CommonsArrayList <> ();
    final ICommonsList <CTDetection> aErrors = new CommonsArrayList <> ();
    for (final Scenario aScenario : aScenarios)
      try
      {
        if (aScenario.matches (aDocument))
          aMatches.add (new ScenarioMatch (aScenario, false, aParsedSource));
      }
      catch (final SaxonApiException ex)
      {
        LOGGER.error ("Error evaluating the match expression of scenario '" + aScenario.getName () + "'", ex);
        aErrors.add (Detection.error (CODE_SCENARIO_MATCH_ERROR,
                                      sResourceID,
                                      "The match expression of scenario '" +
                                                   aScenario.getName () +
                                                   "' could not be evaluated: " +
                                                   ex.getMessage ()).build ());
      }
    // All scenarios are evaluated first, so the report names every broken expression
    if (aErrors.isNotEmpty ())
      return _failure (aErrors);
    if (aMatches.isEmpty ())
      return _failure (List.of (Detection.error (CODE_NO_SCENARIO_MATCHED,
                                                 sResourceID,
                                                 "None of the configured scenarios matches the document").build ()));

    final ICommonsList <CTDetection> aDetections = new CommonsArrayList <> ();
    for (final ScenarioMatch aMatch : aMatches)
      aDetections.add (aboutScenario (aMatch,
                                      CODE_SCENARIO_MATCHED,
                                      "Scenario '" +
                                                             aMatch.getScenarioName () +
                                                             (aMatch.getScenario ().isUnconditional ()
                                                                                                       ? "' applies unconditionally"
                                                                                                       : "' matched"),
                                      null));
    return new StepResult <> (CTStepResult.SUCCESS, aMatches, new DetectionList (aDetections));
  }
}
