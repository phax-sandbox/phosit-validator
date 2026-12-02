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
import java.util.stream.Collectors;

import org.conformatron.api.model.action.CTStepResult;
import org.conformatron.api.model.detection.CTDetection;
import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.phosit.validator.core.config.ScenarioMatch;
import com.helger.phosit.validator.core.model.Detection;
import com.helger.phosit.validator.core.model.DetectionList;

/**
 * Step 4, select-scenario: at most one candidate may have been matched by expression; the
 * unconditional ones are applied in addition. The result lists the applied scenarios, the selected
 * one first.
 *
 * @author Andreas Schmitz
 */
@Immutable
public final class StepSelectScenario
{
  public static final String CODE_SCENARIO_SELECTED = "scenario-selected";
  public static final String CODE_SCENARIO_AMBIGUOUS = "scenario-ambiguous";

  private StepSelectScenario ()
  {}

  public static @NonNull StepResult <ICommonsList <ScenarioMatch>> execute (@NonNull @Nonempty final List <ScenarioMatch> aCandidates)
  {
    ValueEnforcer.notEmpty (aCandidates, "Candidates");
    final String sResourceID = aCandidates.get (0).getParsedSource ().getSource ().getName ();
    final List <ScenarioMatch> aMatched = aCandidates.stream ().filter (x -> !x.isUnconditional ()).toList ();
    if (aMatched.size () > 1)
    {
      final String sNames = aMatched.stream ().map (ScenarioMatch::getScenarioName).collect (Collectors.joining (", "));
      return new StepResult <> (CTStepResult.FAILURE,
                                new CommonsArrayList <> (),
                                DetectionList.of (Detection.error (CODE_SCENARIO_AMBIGUOUS,
                                                                   sResourceID,
                                                                   "More than one scenario matches the document: " +
                                                                                sNames).build ()));
    }

    final ICommonsList <ScenarioMatch> aApplied = new CommonsArrayList <> (aMatched);
    aCandidates.stream ().filter (ScenarioMatch::isUnconditional).forEach (aApplied::add);
    final ICommonsList <CTDetection> aDetections = new CommonsArrayList <> ();
    for (final ScenarioMatch aMatch : aApplied)
    {
      String sText = "Scenario '" + aMatch.getScenarioName () + "' selected";
      if (aMatch.isUnconditional ())
        sText = "Scenario '" +
                aMatch.getScenarioName () +
                "' applies unconditionally and is selected" +
                (aMatch == aApplied.get (0) ? "" : " in addition");
      // Embedding the declaration shows in the report which rules were applied
      aDetections.add (StepDetectScenarios.aboutScenario (aMatch,
                                                          CODE_SCENARIO_SELECTED,
                                                          sText,
                                                          aMatch.getScenario ().getDeclarationXML ()));
    }
    return new StepResult <> (CTStepResult.SUCCESS, aApplied, new DetectionList (aDetections));
  }
}
