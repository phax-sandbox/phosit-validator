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

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

import org.conformatron.api.model.conformance.CTComputeConformanceResult;
import org.conformatron.api.model.conformance.CTConformanceResult;
import org.conformatron.api.model.conformance.CTDecision;
import org.conformatron.api.model.detection.CTDetection;
import org.conformatron.api.model.rule.CTApplyRulesResult;
import org.conformatron.api.model.rule.CTPreparedRuleSet;
import org.conformatron.api.model.validation.CTResolvedValidationArtifact;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.helger.collection.commons.ICommonsList;
import com.helger.phosit.validator.core.config.ScenarioMatch;
import com.helger.phosit.validator.core.config.ScenarioSet;
import com.helger.phosit.validator.core.model.ConformanceTarget;
import com.helger.phosit.validator.core.model.ParsedXmlSource;
import com.helger.phosit.validator.core.repo.ArtifactResolver;
import com.helger.phosit.validator.core.step.StepApplyRules;
import com.helger.phosit.validator.core.step.StepComputeConformance;
import com.helger.phosit.validator.core.step.StepDecision;
import com.helger.phosit.validator.core.step.StepDetectScenarios;
import com.helger.phosit.validator.core.step.StepParseDocument;
import com.helger.phosit.validator.core.step.StepPrepareRules;
import com.helger.phosit.validator.core.step.StepResult;
import com.helger.phosit.validator.core.step.StepRetrieveArtifacts;
import com.helger.phosit.validator.core.step.StepSelectScenario;
import com.helger.phosit.validator.testdata.TestResources;

/**
 * <b>End-to-end walkthrough of the canonical pipeline, steps 2–9</b>, composed exclusively from the
 * new-API actions — no legacy {@code CheckAction} involved:
 *
 * <pre>
 * 2 PARSE_DOCUMENT → 3 DETECT_SCENARIOS → 4 SELECT_SCENARIO → 5 RETRIEVE_ARTIFACTS
 *                  → 6 PREPARE_RULES    → 7 APPLY_RULES     → 8 COMPUTE_CONFORMANCE → 9 DECISION_RECOMMENDATION
 * </pre>
 *
 * Step 1 (DETECT_SYNTAX) is not implemented yet. The handshake objects cross every step boundary
 * exactly as specified: {@code ICTParsedValidationSource} → {@code ICTScenarioMatch} →
 * {@code ICTResolvedValidationArtifact} → {@code ICTPreparedRuleSet} → {@code ICTApplyRulesResult}
 * → {@code ICTComputeConformanceResult}.
 */
public class CanonicalPipelineTest
{

  private ScenarioSet configuration;

  @BeforeEach
  public void setup ()
  {
    this.configuration = TestHelper.load (TestResources.Simple.SCENARIOS_WITH_SCH);
  }

  /**
   * Runs the full chain 2–9 and returns the step-8 result; asserts every intermediate step
   * succeeded.
   */
  private StepResult <CTComputeConformanceResult> runPipeline (final URI document, final List <String> trace)
  {
    // step 2: PARSE_DOCUMENT — DOM-based reference action, retains bytes + hash
    final StepResult <ParsedXmlSource> parsed = StepParseDocument.execute (TestHelper.read (document));
    assertThat (parsed.isSuccess ()).isTrue ();
    trace.addAll (codes (parsed.detections ().getAll ()));

    // step 3: DETECT_SCENARIOS — the DOM is wrapped into the Saxon model for the XPath matching
    final StepResult <ICommonsList <ScenarioMatch>> detected = StepDetectScenarios.execute (this.configuration.scenarios (),
                                                                                            parsed.value (),
                                                                                            null);
    assertThat (detected.isSuccess ()).isTrue ();
    trace.addAll (codes (detected.detections ().getAll ()));

    // step 4: SELECT_SCENARIO — strict: exactly one candidate
    final StepResult <ICommonsList <ScenarioMatch>> selected = StepSelectScenario.execute (detected.value ());
    assertThat (selected.isSuccess ()).isTrue ();
    trace.addAll (codes (selected.detections ().getAll ()));

    // step 5: RETRIEVE_ARTIFACTS — repository-confined resolution of the scenario's references
    final StepResult <ICommonsList <CTResolvedValidationArtifact>> retrieved = StepRetrieveArtifacts.execute (new ArtifactResolver (TestResources.Simple.REPOSITORY_URI,
                                                                                                                                    true),
                                                                                                              selected.value ()
                                                                                                                      .get (0)
                                                                                                                      .getArtifactReferences (),
                                                                                                              selected.value ()
                                                                                                                      .get (0)
                                                                                                                      .getParsedSource ()
                                                                                                                      .getSource ()
                                                                                                                      .getName ());
    assertThat (retrieved.isSuccess ()).isTrue ();
    trace.addAll (codes (retrieved.detections ().getAll ()));

    // step 6: PREPARE_RULES — transpile + compile into engine-ready rule sets
    final StepResult <ICommonsList <CTPreparedRuleSet>> prepared = StepPrepareRules.execute (this.configuration.scenarios ()
                                                                                                               .get (0)
                                                                                                               .getRepository (),
                                                                                             retrieved.value (),
                                                                                             selected.value ()
                                                                                                     .get (0)
                                                                                                     .getParsedSource ()
                                                                                                     .getSource ()
                                                                                                     .getName ());
    assertThat (prepared.isSuccess ()).isTrue ();
    trace.addAll (codes (prepared.detections ().getAll ()));

    // step 7: APPLY_RULES — on the retained bytes; findings do not fail the step; scenario
    // overrides applied
    final StepResult <CTApplyRulesResult> applied = StepApplyRules.execute (parsed.value (),
                                                                            prepared.value (),
                                                                            selected.value ()
                                                                                    .get (0)
                                                                                    .getScenario ()
                                                                                    .getSeverityOverrides ());
    assertThat (applied.isSuccess ()).isTrue ();
    trace.addAll (codes (applied.detections ().getAll ()));

    // step 8: COMPUTE_CONFORMANCE — scenario-wide default target derived from the selected scenario
    final StepResult <CTComputeConformanceResult> conformance = StepComputeConformance.execute (applied.value (),
                                                                                                List.of (ConformanceTarget.ofScenario (selected.value ()
                                                                                                                                               .get (0))));
    assertThat (conformance.isSuccess ()).isTrue ();
    trace.addAll (codes (conformance.detections ().getAll ()));

    // step 9: DECISION_RECOMMENDATION — the terminal verdict over all conformance statements
    final StepResult <CTDecision> decision = StepDecision.execute (conformance.value ());
    assertThat (decision.isSuccess ()).isTrue ();
    trace.addAll (codes (decision.detections ().getAll ()));
    return conformance;
  }

  private static List <String> codes (final List <CTDetection> detections)
  {
    return detections.stream ().map (CTDetection::getCode).toList ();
  }

  @Test
  public void testConformantDocumentPassesAllSteps ()
  {
    final List <String> trace = new ArrayList <> ();
    final StepResult <CTComputeConformanceResult> conformance = runPipeline (TestResources.Simple.SIMPLE_VALID, trace);

    assertThat (conformance.value ().hasNonConformantTarget ()).isFalse ();
    assertThat (conformance.value ().getAllStatements ()).extracting ("result")
                                                         .containsOnly (CTConformanceResult.CONFORMANT);

    // the full audit trail across all steps, in pipeline order
    assertThat (trace).containsExactly (//
                                        StepParseDocument.CODE_DOCUMENT_PARSED, // step 2
                                        StepDetectScenarios.CODE_SCENARIO_MATCHED, // step 3
                                        StepSelectScenario.CODE_SCENARIO_SELECTED, // step 4
                                        StepRetrieveArtifacts.CODE_ARTIFACTS_RETRIEVED,
                                        StepRetrieveArtifacts.CODE_ARTIFACTS_RETRIEVED, // step
                                                                                        // 5
                                        StepPrepareRules.CODE_RULE_COMPILED,
                                        StepPrepareRules.CODE_RULE_COMPILED, // step 6
                                        StepApplyRules.CODE_RULES_APPLIED,
                                        StepApplyRules.CODE_RULES_APPLIED, // step 7
                                        StepComputeConformance.CODE_TARGET_CONFORMANT,
                                        StepComputeConformance.CODE_TARGET_CONFORMANT, // step
                                                                                       // 8
                                        StepDecision.CODE_ACCEPT); // step 9
  }

  @Test
  public void testNonConformantDocumentIsTraceableToTheDrivingRuleSet ()
  {
    final List <String> trace = new ArrayList <> ();
    final StepResult <CTComputeConformanceResult> conformance = runPipeline (TestResources.Simple.SCHEMATRON_INVALID,
                                                                             trace);

    assertThat (conformance.value ().hasNonConformantTarget ()).isTrue ();
    // XSD passed, the schematron drove the non-conformance — per-rule-set traceability
    assertThat (conformance.value ().getAllStatements ()).extracting ("result")
                                                         .containsExactly (CTConformanceResult.CONFORMANT,
                                                                           CTConformanceResult.NON_CONFORMANT);
    // the violated assert id travels through as detection code (step-07 spec)
    assertThat (trace).contains ("content-1",
                                 StepComputeConformance.CODE_TARGET_NON_CONFORMANT,
                                 StepDecision.CODE_REJECT);
  }
}
