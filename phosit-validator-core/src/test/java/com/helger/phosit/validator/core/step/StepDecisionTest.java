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

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.conformatron.api.model.action.CTActionType;
import org.conformatron.api.model.action.CTStepResult;
import org.conformatron.api.model.conformance.CTConformanceResult;
import org.conformatron.api.model.conformance.CTConformanceStatement;
import org.conformatron.api.model.conformance.CTDecision;
import org.conformatron.api.model.detection.CTDetection;
import org.conformatron.api.model.detection.CTStandardSeverity;
import org.conformatron.api.model.rule.CTApplyRulesResult;
import org.conformatron.api.model.rule.CTPreparedRuleSet;
import org.conformatron.api.model.scenario.CTConformanceTarget;
import org.conformatron.api.model.source.CTParsedValidationSource;
import org.conformatron.api.model.validation.CTResolvedValidationArtifact;
import org.conformatron.api.model.validation.CTValidationArtifactReference;
import org.junit.jupiter.api.Test;

import com.helger.collection.commons.ICommonsList;
import com.helger.phosit.validator.core.TestHelper;
import com.helger.phosit.validator.core.model.ArtifactReference;
import com.helger.phosit.validator.core.model.ComputeConformanceResult;
import com.helger.phosit.validator.core.model.ConformanceStatement;
import com.helger.phosit.validator.core.model.ConformanceTarget;
import com.helger.phosit.validator.core.model.Detection;
import com.helger.phosit.validator.core.model.DetectionList;
import com.helger.phosit.validator.core.repo.ArtifactResolver;
import com.helger.phosit.validator.core.repo.ContentRepository;
import com.helger.phosit.validator.testdata.TestResources;

/**
 * Tests {@link StepDecision} (step 9) on real step-8 results — one test per specified path.
 */
public class StepDecisionTest
{

  // the shared test repository is a jar once the module is packaged, so both steps must be allowed
  // into an archive
  private final ContentRepository repository = TestHelper.createRepository ();

  private static final CTConformanceTarget TARGET = new ConformanceTarget ("simple-target",
                                                                           "Simple Target",
                                                                           List.of ("simple.xsd", "simple.sch"),
                                                                           null);

  private CTApplyRulesResult applyRules (final URI document, final String... references)
  {
    final CTParsedValidationSource parsed = StepParseDocument.execute (TestHelper.read (document)).value ();
    final List <CTValidationArtifactReference> refs = List.of (references)
                                                          .stream ()
                                                          .map (r -> (CTValidationArtifactReference) ArtifactReference.of (r))
                                                          .toList ();
    final StepResult <ICommonsList <CTResolvedValidationArtifact>> retrieved = StepRetrieveArtifacts.execute (new ArtifactResolver (TestResources.Simple.REPOSITORY_URI,
                                                                                                                                    true),
                                                                                                              refs,
                                                                                                              "test");
    final List <CTPreparedRuleSet> ruleSets = StepPrepareRules.execute (this.repository, retrieved.value (), "test")
                                                              .value ();
    return StepApplyRules.execute (parsed, ruleSets, Map.of ()).value ();
  }

  private static CTDetection only (final StepResult <CTDecision> result)
  {
    assertThat (result.detections ().getAll ()).as ("exactly one summary detection").hasSize (1);
    return result.detections ().getAll ().get (0);
  }

  @Test
  public void testAllTargetsConformantIsAccepted ()
  {
    final StepResult <CTDecision> result = StepDecision.execute (StepComputeConformance.execute (applyRules (TestResources.Simple.SIMPLE_VALID,
                                                                                                             "simple.xsd",
                                                                                                             "simple.sch"),
                                                                                                 List.of (TARGET))
                                                                                       .value ());

    assertThat (result.isSuccess ()).isTrue ();
    assertThat (result.value ()).isEqualTo (CTDecision.ACCEPT);
    final CTDetection detection = only (result);
    assertThat (detection.getCode ()).isEqualTo (StepDecision.CODE_ACCEPT);
    assertThat (detection.getSeverity ()).isEqualTo (CTStandardSeverity.NONE);
    // the decision travels as an attribute a consumer can read without parsing text
    assertThat (((Detection) detection).getAttributes ()).containsEntry (Detection.ATTR_DECISION, "ACCEPT");
    assertThat (only (result).getText ().getDisplayTextLocaleIndependent ()).contains ("Simple Target");
  }

  @Test
  public void testNonConformantTargetIsRejectedNamingTheRuleSet ()
  {
    final StepResult <CTDecision> result = StepDecision.execute (StepComputeConformance.execute (applyRules (TestResources.Simple.SCHEMATRON_INVALID,
                                                                                                             "simple.xsd",
                                                                                                             "simple.sch"),
                                                                                                 List.of (TARGET))
                                                                                       .value ());

    assertThat (result.value ()).isEqualTo (CTDecision.REJECT);
    final CTDetection detection = only (result);
    assertThat (detection.getCode ()).isEqualTo (StepDecision.CODE_REJECT);
    assertThat (detection.getSeverity ().isError ()).isTrue ();
    // per-step provenance: the rationale points at the rule set that drove the rejection, not just
    // "rejected"
    assertThat (only (result).getText ().getDisplayTextLocaleIndependent ()).contains ("Simple Target")
                                                                            .contains ("simple.sch")
                                                                            .doesNotContain ("simple.xsd");
  }

  @Test
  public void testCancelledRunIsRejectedNamingTheStep ()
  {
    final CTDetection notWellformed = Detection.error (StepParseDocument.CODE_NOT_WELLFORMED,
                                                       "broken.xml",
                                                       "not well-formed").build ();

    final StepResult <CTDecision> result = StepDecision.executeCancelled (CTActionType.PARSE_DOCUMENT,
                                                                          DetectionList.of (notWellformed),
                                                                          "broken.xml");

    assertThat (result.status ()).isEqualTo (CTStepResult.SUCCESS);
    assertThat (result.value ()).isEqualTo (CTDecision.REJECT);
    assertThat (only (result).getText ().getDisplayTextLocaleIndependent ()).contains (CTActionType.PARSE_DOCUMENT
                                                                                                                  .getName ())
                                                                            .contains (StepParseDocument.CODE_NOT_WELLFORMED);
    assertThat (only (result).getLocation ().getResourceId ()).isEqualTo ("broken.xml");
  }

  @Test
  public void testInconclusiveTargetAsksForFurtherEvaluation ()
  {
    // INCONCLUSIVE is not producible by step 8 yet (issue 04a), so the statement is built by hand
    final CTApplyRulesResult applied = applyRules (TestResources.Simple.SIMPLE_VALID, "simple.xsd");
    final LinkedHashMap <CTPreparedRuleSet, CTConformanceStatement> statements = new LinkedHashMap <> ();
    statements.put (applied.getResultsByRuleSet ().keySet ().iterator ().next (),
                    new ConformanceStatement (TARGET,
                                              CTConformanceResult.INCONCLUSIVE,
                                              "acceptSelector could not be evaluated"));

    final StepResult <CTDecision> result = StepDecision.execute (new ComputeConformanceResult (applied, statements));

    assertThat (result.value ()).isEqualTo (CTDecision.EVALUATE_FURTHER);
    final CTDetection detection = only (result);
    assertThat (detection.getCode ()).isEqualTo (StepDecision.CODE_EVALUATE_FURTHER);
    assertThat (detection.getSeverity ()).isEqualTo (CTStandardSeverity.WARNING);
    assertThat (only (result).getText ().getDisplayTextLocaleIndependent ()).contains (
                                                                                       "acceptSelector could not be evaluated");
  }

  @Test
  public void testEmptyConformanceIsRejected ()
  {
    // step 8 skipped (nothing to evaluate) must not end in an acceptance
    final StepResult <CTDecision> result = StepDecision.execute (new ComputeConformanceResult (applyRules (TestResources.Simple.SIMPLE_VALID),
                                                                                               new LinkedHashMap <> ()));

    assertThat (result.value ()).isEqualTo (CTDecision.REJECT);
    assertThat (only (result).getText ().getDisplayTextLocaleIndependent ()).contains ("No conformance statement");
  }
}
