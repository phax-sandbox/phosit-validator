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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.conformatron.api.model.action.CTStepResult;
import org.conformatron.api.model.conformance.CTComputeConformanceResult;
import org.conformatron.api.model.conformance.CTConformanceResult;
import org.conformatron.api.model.conformance.CTConformanceStatement;
import org.conformatron.api.model.detection.CTDetection;
import org.conformatron.api.model.detection.CTDetectionList;
import org.conformatron.api.model.detection.CTStandardSeverity;
import org.conformatron.api.model.rule.CTApplyRulesResult;
import org.conformatron.api.model.rule.CTPreparedRuleSet;
import org.conformatron.api.model.scenario.CTConformanceTarget;
import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.phosit.validator.core.model.ComputeConformanceResult;
import com.helger.phosit.validator.core.model.ConformanceStatement;
import com.helger.phosit.validator.core.model.Detection;
import com.helger.phosit.validator.core.model.DetectionList;
import com.helger.phosit.validator.core.model.DetectionLocation;
import com.helger.phosit.validator.core.model.PreparedRuleSet;

/**
 * Step 8, compute-conformance: one statement per rule set. Errors or a skipped execution mean
 * non-conformant.
 *
 * @author Andreas Schmitz
 */
@Immutable
public final class StepComputeConformance
{
  public static final String CODE_TARGET_CONFORMANT = "target-conformant";
  public static final String CODE_TARGET_NON_CONFORMANT = "target-non-conformant";
  public static final String CODE_STEP_SKIPPED = "step-skipped";

  private StepComputeConformance ()
  {}

  public static @NonNull StepResult <CTComputeConformanceResult> execute (@NonNull final CTApplyRulesResult aApplied,
                                                                          @NonNull @Nonempty final List <? extends CTConformanceTarget> aTargets)
  {
    ValueEnforcer.notNull (aApplied, "ApplyRulesResult");
    ValueEnforcer.notEmpty (aTargets, "Targets");
    for (final CTConformanceTarget aTarget : aTargets)
      if (aTarget.hasAcceptSelector ())
        throw new IllegalArgumentException ("Target '" +
                                            aTarget.getTargetID () +
                                            "' declares an acceptSelector, which is not evaluable before the report model exists");
    final String sResourceID = aApplied.getParsedSource ().getSource ().getName ();
    final LinkedHashMap <CTPreparedRuleSet, CTConformanceStatement> aStatements = new LinkedHashMap <> ();
    final CTComputeConformanceResult aResult = new ComputeConformanceResult (aApplied, aStatements);
    final Map <CTPreparedRuleSet, CTDetectionList> aFindings = aApplied.getResultsByRuleSet ();
    if (aFindings.isEmpty ())
      return new StepResult <> (CTStepResult.SKIPPED,
                                aResult,
                                DetectionList.of (Detection.info (CODE_STEP_SKIPPED,
                                                                  sResourceID,
                                                                  "No rule results to evaluate (reason: no-rule-results)")
                                                           .build ()));

    final ICommonsList <CTDetection> aDetections = new CommonsArrayList <> ();
    aFindings.forEach ( (aRuleSet, aList) -> {
      final String sHref = PreparedRuleSet.getHref (aRuleSet);
      final CTConformanceTarget aTarget = aTargets.stream ()
                                                  .filter (x -> x.getRuleSetReferences ().contains (sHref))
                                                  .findFirst ()
                                                  .orElseThrow ( () -> new IllegalArgumentException ("No conformance target declares rule set '" +
                                                                                                     sHref +
                                                                                                     "'"));
      CTConformanceResult eResult = CTConformanceResult.NON_CONFORMANT;
      final String sRationale;
      final int nErrors = aList.getCount (x -> x.getSeverity ().isError ());
      if (aList.getAll ().stream ().anyMatch (x -> StepApplyRules.CODE_STEP_SKIPPED.equals (x.getCode ())))
        sRationale = "Rule set '" + sHref + "' was not executed";
      else
        if (nErrors > 0)
          sRationale = nErrors + " error detection(s) from rule set '" + sHref + "'";
        else
        {
          eResult = CTConformanceResult.CONFORMANT;
          sRationale = "Rule set '" + sHref + "' passed";
        }
      aStatements.put (aRuleSet, new ConformanceStatement (aTarget, eResult, sRationale));

      final boolean bConformant = eResult.isConformant ();
      final String sTarget = "Target '" + aTarget.getTargetName () + "' ";
      aDetections.add (Detection.builder (bConformant ? CTStandardSeverity.NONE : CTStandardSeverity.ERROR,
                                          bConformant ? CODE_TARGET_CONFORMANT : CODE_TARGET_NON_CONFORMANT,
                                          new DetectionLocation (sResourceID, 0, 0, null, sHref),
                                          sTarget + (bConformant ? "conformant" : "non-conformant: " + sRationale))
                                .attribute (Detection.ATTR_TARGET_ID, aTarget.getTargetID ())
                                .attribute (Detection.ATTR_CONFORMANCE, eResult.name ())
                                .build ());
    });
    return new StepResult <> (CTStepResult.SUCCESS,
                              new ComputeConformanceResult (aApplied, aStatements),
                              new DetectionList (aDetections));
  }
}
