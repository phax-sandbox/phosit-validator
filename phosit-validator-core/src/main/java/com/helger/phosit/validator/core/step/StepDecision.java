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

import java.util.stream.Collectors;

import org.conformatron.api.model.action.CTActionType;
import org.conformatron.api.model.action.CTStepResult;
import org.conformatron.api.model.conformance.CTComputeConformanceResult;
import org.conformatron.api.model.conformance.CTConformanceResult;
import org.conformatron.api.model.conformance.CTDecision;
import org.conformatron.api.model.detection.CTDetection;
import org.conformatron.api.model.detection.CTDetectionList;
import org.conformatron.api.model.detection.CTStandardSeverity;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.phosit.validator.core.model.Detection;
import com.helger.phosit.validator.core.model.DetectionList;
import com.helger.phosit.validator.core.model.DetectionLocation;
import com.helger.phosit.validator.core.model.PreparedRuleSet;

/**
 * Step 9, decision-recommendation: turns the conformance statements into one decision. It always
 * runs, also for a cancelled run. The rationale is the text of its single detection.
 *
 * @author Andreas Schmitz
 */
@Immutable
public final class StepDecision
{
  /** The name of this step in the report; the conformatron API does not know it yet */
  public static final String STEP_NAME = "decision-recommendation";
  public static final String CODE_ACCEPT = "decision-accept";
  public static final String CODE_REJECT = "decision-reject";
  public static final String CODE_EVALUATE_FURTHER = "decision-evaluate-further";

  private static final String UNKNOWN_RESOURCE = "document";

  private StepDecision ()
  {}

  /** Decide a run that reached step 8. */
  public static @NonNull StepResult <CTDecision> execute (@NonNull final CTComputeConformanceResult aConformance)
  {
    ValueEnforcer.notNull (aConformance, "Conformance");
    final String sResourceID = aConformance.getParsedSource ().getSource ().getName ();
    if (aConformance.isEmpty ())
      return _reject ("No conformance statement was computed (step 8 had no rule results to evaluate)", sResourceID);
    if (aConformance.hasNonConformantTarget ())
      return _reject (_describe (aConformance, CTConformanceResult.NON_CONFORMANT, "non-conformant"), sResourceID);
    if (aConformance.isInconclusive ())
      return _result (CTDecision.EVALUATE_FURTHER,
                      CODE_EVALUATE_FURTHER,
                      CTStandardSeverity.WARNING,
                      _describe (aConformance, CTConformanceResult.INCONCLUSIVE, "inconclusive"),
                      sResourceID);
    final var aTargets = aConformance.getAllStatements ()
                                     .stream ()
                                     .map (x -> x.getTarget ().getTargetName ())
                                     .distinct ()
                                     .toList ();
    return _result (CTDecision.ACCEPT,
                    CODE_ACCEPT,
                    CTStandardSeverity.NONE,
                    "All " + aTargets.size () + " conformance target(s) conformant: " + String.join (", ", aTargets),
                    sResourceID);
  }

  /** Decide a run that was cancelled before step 8: always a rejection. */
  public static @NonNull StepResult <CTDecision> executeCancelled (@NonNull final CTActionType eCancelledAt,
                                                                   @NonNull final CTDetectionList aDetections,
                                                                   @Nullable final String sResourceID)
  {
    ValueEnforcer.notNull (eCancelledAt, "CancelledAt");
    ValueEnforcer.notNull (aDetections, "Detections");
    final String sCodes = aDetections.getAll ()
                                     .stream ()
                                     .filter (x -> x.getSeverity ().isError ())
                                     .map (CTDetection::getCode)
                                     .distinct ()
                                     .collect (Collectors.joining (", "));
    return _reject ("Run cancelled at " + eCancelledAt.getName () + (sCodes.isEmpty () ? "" : ": " + sCodes),
                    sResourceID != null ? sResourceID : UNKNOWN_RESOURCE);
  }

  private static @NonNull String _describe (@NonNull final CTComputeConformanceResult aConformance,
                                            @NonNull final CTConformanceResult eResult,
                                            @NonNull final String sLabel)
  {
    return aConformance.getStatementsByRuleSet ()
                       .entrySet ()
                       .stream ()
                       .filter (x -> x.getValue ().getResult () == eResult)
                       .map (x -> "Target '" +
                                  x.getValue ().getTarget ().getTargetName () +
                                  "' " +
                                  sLabel +
                                  " (rule set " +
                                  PreparedRuleSet.getHref (x.getKey ()) +
                                  (x.getValue ().getRationale () != null ? " — " + x.getValue ().getRationale () : "") +
                                  ")")
                       .collect (Collectors.joining ("; "));
  }

  private static @NonNull StepResult <CTDecision> _reject (@NonNull final String sRationale,
                                                           @NonNull final String sResourceID)
  {
    return _result (CTDecision.REJECT, CODE_REJECT, CTStandardSeverity.ERROR, sRationale, sResourceID);
  }

  private static @NonNull StepResult <CTDecision> _result (@NonNull final CTDecision eDecision,
                                                           @NonNull final String sCode,
                                                           @NonNull final CTStandardSeverity eSeverity,
                                                           @NonNull final String sRationale,
                                                           @NonNull final String sResourceID)
  {
    return new StepResult <> (CTStepResult.SUCCESS,
                              eDecision,
                              DetectionList.of (Detection.builder (eSeverity,
                                                                   sCode,
                                                                   DetectionLocation.of (sResourceID),
                                                                   sRationale)
                                                         .attribute (Detection.ATTR_DECISION, eDecision.name ())
                                                         .build ()));
  }
}
