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
package com.helger.phosit.validator.core;

import java.io.IOException;
import java.io.OutputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.conformatron.api.model.action.CTActionType;
import org.conformatron.api.model.conformance.CTComputeConformanceResult;
import org.conformatron.api.model.conformance.CTDecision;
import org.conformatron.api.model.detection.CTDetection;
import org.conformatron.api.model.detection.CTDetectionList;
import org.conformatron.api.model.rule.CTApplyRulesResult;
import org.conformatron.api.model.rule.CTPreparedRuleSet;
import org.conformatron.api.model.validation.CTResolvedValidationArtifact;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.phosit.validator.core.config.ScenarioMatch;
import com.helger.phosit.validator.core.model.DetectionList;
import com.helger.phosit.validator.core.model.ParsedXmlSource;
import com.helger.phosit.validator.core.report.CVRWriter;
import com.helger.phosit.validator.core.step.StepDecision;
import com.helger.phosit.validator.core.step.StepResult;
import com.helger.phosit.validator.xvrl.jaxb.XvrlReportsType;

/**
 * The result of a validation run: the decision and the results of every step the run reached. The
 * results from the cancellation point onwards are <code>null</code>; step 9 runs in every case.
 *
 * @author Andreas Schmitz
 */
@Immutable
public final class ValidationResult
{
  private final StepResult <ParsedXmlSource> m_aParse;
  private final StepResult <ICommonsList <ScenarioMatch>> m_aDetect;
  private final StepResult <ICommonsList <ScenarioMatch>> m_aSelect;
  private final StepResult <ICommonsList <CTResolvedValidationArtifact>> m_aRetrieve;
  private final StepResult <ICommonsList <CTPreparedRuleSet>> m_aPrepare;
  private final StepResult <CTApplyRulesResult> m_aApply;
  private final StepResult <CTComputeConformanceResult> m_aConformance;
  private final StepResult <CTDecision> m_aDecision;
  private final CVRWriter m_aWriter;

  public ValidationResult (@NonNull final CVRWriter aWriter,
                           @NonNull final StepResult <ParsedXmlSource> aParse,
                           @Nullable final StepResult <ICommonsList <ScenarioMatch>> aDetect,
                           @Nullable final StepResult <ICommonsList <ScenarioMatch>> aSelect,
                           @Nullable final StepResult <ICommonsList <CTResolvedValidationArtifact>> aRetrieve,
                           @Nullable final StepResult <ICommonsList <CTPreparedRuleSet>> aPrepare,
                           @Nullable final StepResult <CTApplyRulesResult> aApply,
                           @Nullable final StepResult <CTComputeConformanceResult> aConformance)
  {
    ValueEnforcer.notNull (aWriter, "Writer");
    ValueEnforcer.notNull (aParse, "Parse");
    m_aWriter = aWriter;
    m_aParse = aParse;
    m_aDetect = aDetect;
    m_aSelect = aSelect;
    m_aRetrieve = aRetrieve;
    m_aPrepare = aPrepare;
    m_aApply = aApply;
    m_aConformance = aConformance;
    m_aDecision = aConformance != null ? StepDecision.execute (aConformance.value ())
                                       : StepDecision.executeCancelled (getCancelledAt (),
                                                                        getCancelDetections (),
                                                                        getDocumentName ());
  }

  public @NonNull StepResult <ParsedXmlSource> getParse ()
  {
    return m_aParse;
  }

  public @Nullable StepResult <ICommonsList <ScenarioMatch>> getDetect ()
  {
    return m_aDetect;
  }

  public @Nullable StepResult <ICommonsList <ScenarioMatch>> getSelect ()
  {
    return m_aSelect;
  }

  public @Nullable StepResult <ICommonsList <CTResolvedValidationArtifact>> getRetrieve ()
  {
    return m_aRetrieve;
  }

  public @Nullable StepResult <ICommonsList <CTPreparedRuleSet>> getPrepare ()
  {
    return m_aPrepare;
  }

  public @Nullable StepResult <CTApplyRulesResult> getApply ()
  {
    return m_aApply;
  }

  public @Nullable StepResult <CTComputeConformanceResult> getConformance ()
  {
    return m_aConformance;
  }

  public @NonNull StepResult <CTDecision> getDecisionStep ()
  {
    return m_aDecision;
  }

  /** @return The verdict. A cancelled run is a rejection. */
  public @NonNull CTDecision getDecision ()
  {
    return m_aDecision.value ();
  }

  /** @return Why the run decided this way. */
  public @NonNull String getRationale ()
  {
    return m_aDecision.detections ().getAll ().get (0).getText ().getDisplayTextLocaleIndependent ();
  }

  /** @return <code>true</code> if the run completed and no target is non-conformant */
  public boolean isConformant ()
  {
    return isCompleted () && !m_aConformance.value ().hasNonConformantTarget ();
  }

  /** @return <code>true</code> if the run reached the conformance statement */
  public boolean isCompleted ()
  {
    return m_aConformance != null;
  }

  /** @return The step that cancelled the run, or <code>null</code> if it completed. */
  public @Nullable CTActionType getCancelledAt ()
  {
    if (isCompleted ())
      return null;
    if (!m_aParse.isSuccess ())
      return CTActionType.PARSE_DOCUMENT;
    if (m_aDetect != null && !m_aDetect.isSuccess ())
      return CTActionType.DETECT_SCENARIOS;
    if (m_aSelect != null && !m_aSelect.isSuccess ())
      return CTActionType.SELECT_SCENARIO;
    if (m_aRetrieve != null && !m_aRetrieve.isSuccess ())
      return CTActionType.RETRIEVE_ARTIFACTS;
    if (m_aPrepare != null && !m_aPrepare.isSuccess ())
      return CTActionType.PREPARE_RULES;
    if (m_aApply != null && !m_aApply.isSuccess ())
      return CTActionType.APPLY_RULES;
    return CTActionType.COMPUTE_CONFORMANCE;
  }

  /** @return The detections of the step that cancelled the run; empty if it completed. */
  public @NonNull CTDetectionList getCancelDetections ()
  {
    final CTActionType eAt = getCancelledAt ();
    final StepResult <?> aStep = eAt == null ? null : switch (eAt)
    {
      case PARSE_DOCUMENT -> m_aParse;
      case DETECT_SCENARIOS -> m_aDetect;
      case SELECT_SCENARIO -> m_aSelect;
      case RETRIEVE_ARTIFACTS -> m_aRetrieve;
      case PREPARE_RULES -> m_aPrepare;
      case APPLY_RULES -> m_aApply;
      default -> null;
    };
    return aStep != null ? aStep.detections () : DetectionList.of ();
  }

  /** @return Every detection of the run in pipeline order, including the decision. */
  @ReturnsMutableCopy
  public @NonNull ICommonsList <CTDetection> getAllDetections ()
  {
    final ICommonsList <CTDetection> ret = new CommonsArrayList <> ();
    for (final StepResult <?> aStep : new StepResult <?> [] { m_aParse,
                                                              m_aDetect,
                                                              m_aSelect,
                                                              m_aRetrieve,
                                                              m_aPrepare,
                                                              m_aApply,
                                                              m_aConformance,
                                                              m_aDecision })
      if (aStep != null)
        ret.addAll (aStep.detections ().getAll ());
    return ret;
  }

  /**
   * @return The name of the selected scenario, or <code>null</code> if the run cancelled before.
   */
  public @Nullable String getSelectedScenarioName ()
  {
    return m_aSelect == null || m_aSelect.value ().isEmpty () ? null : m_aSelect.value ().get (0).getScenarioName ();
  }

  /** @return The names of all applied scenarios, the selected one first. */
  @ReturnsMutableCopy
  public @NonNull ICommonsList <String> getAppliedScenarioNames ()
  {
    return m_aSelect == null ? new CommonsArrayList <> ()
                             : new CommonsArrayList <> (m_aSelect.value (), ScenarioMatch::getScenarioName);
  }

  /** @return The messages of all errors, in pipeline order. */
  @ReturnsMutableCopy
  public @NonNull List <String> getProcessingErrors ()
  {
    return getAllDetections ().stream ()
                              .filter (x -> x.getSeverity ().isError ())
                              .map (x -> x.getText ().getDisplayTextLocaleIndependent ())
                              .toList ();
  }

  /** @return What each rule set found; empty if the run cancelled before step 7. */
  @ReturnsMutableCopy
  public @NonNull Map <CTPreparedRuleSet, CTDetectionList> getFindingsByRuleSet ()
  {
    return m_aApply == null ? new LinkedHashMap <> () : m_aApply.value ().getResultsByRuleSet ();
  }

  /** @return The name of the validated resource. */
  public @NonNull String getDocumentName ()
  {
    return m_aParse.value ().resource ().getName ();
  }

  /** @return The run as Conformance Validation Report. */
  public @NonNull XvrlReportsType getAsCVR ()
  {
    return m_aWriter.build (this);
  }

  /**
   * Write the Conformance Validation Report in UTF-8. The stream is not closed.
   *
   * @throws IOException
   *         if the report can not be written
   */
  public void writeCVR (@NonNull final OutputStream aOS) throws IOException
  {
    m_aWriter.write (this, aOS);
  }
}
