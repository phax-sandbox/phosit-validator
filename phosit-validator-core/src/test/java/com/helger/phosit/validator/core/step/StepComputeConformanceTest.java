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
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.conformatron.api.model.action.CTStepResult;
import org.conformatron.api.model.conformance.CTComputeConformanceResult;
import org.conformatron.api.model.conformance.CTConformanceResult;
import org.conformatron.api.model.rule.CTApplyRulesResult;
import org.conformatron.api.model.rule.CTPreparedRuleSet;
import org.conformatron.api.model.scenario.CTConformanceTarget;
import org.conformatron.api.model.source.CTParsedValidationSource;
import org.conformatron.api.model.validation.CTResolvedValidationArtifact;
import org.conformatron.api.model.validation.CTValidationArtifactReference;
import org.junit.jupiter.api.Test;

import com.helger.collection.commons.ICommonsList;
import com.helger.phosit.validator.core.TestHelper;
import com.helger.phosit.validator.core.model.ApplyRulesResult;
import com.helger.phosit.validator.core.model.ArtifactReference;
import com.helger.phosit.validator.core.model.ConformanceTarget;
import com.helger.phosit.validator.core.repo.ArtifactResolver;
import com.helger.phosit.validator.core.repo.ContentRepository;
import com.helger.phosit.validator.testdata.TestResources;

/**
 * Tests {@link StepComputeConformance} (step 8) on real step-7 results.
 */
public class StepComputeConformanceTest
{

  private final ContentRepository repository = TestHelper.createRepository ();

  private static final CTConformanceTarget TARGET = new ConformanceTarget ("simple-target",
                                                                           "Simple Target",
                                                                           List.of ("simple.xsd",
                                                                                    "simple.sch",
                                                                                    "simple-runtime-error.sch"),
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

  @Test
  public void testConformantDocument ()
  {
    final StepResult <CTComputeConformanceResult> result = StepComputeConformance.execute (applyRules (TestResources.Simple.SIMPLE_VALID,
                                                                                                       "simple.xsd",
                                                                                                       "simple.sch"),
                                                                                           List.of (TARGET));

    assertThat (result.isSuccess ()).isTrue ();
    assertThat (result.value ().hasNonConformantTarget ()).isFalse ();
    // per-rule-set granularity: one statement per rule set
    assertThat (result.value ().getStatementsByRuleSet ()).hasSize (2);
    assertThat (result.value ().getAllStatements ()).extracting ("result")
                                                    .containsOnly (CTConformanceResult.CONFORMANT);
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsOnly (StepComputeConformance.CODE_TARGET_CONFORMANT);
  }

  @Test
  public void testFindingsMakeTheTargetNonConformant ()
  {
    final StepResult <CTComputeConformanceResult> result = StepComputeConformance.execute (applyRules (TestResources.Simple.SCHEMATRON_INVALID,
                                                                                                       "simple.xsd",
                                                                                                       "simple.sch"),
                                                                                           List.of (TARGET));

    assertThat (result.isSuccess ()).isTrue ();
    assertThat (result.value ().hasNonConformantTarget ()).isTrue ();
    // the XSD rule set passed, the schematron rule set drove the non-conformance — traceable per
    // rule set
    assertThat (result.value ().getAllStatements ()).extracting ("result")
                                                    .containsExactly (CTConformanceResult.CONFORMANT,
                                                                      CTConformanceResult.NON_CONFORMANT);
    assertThat (result.detections ().containsAtLeastOneError ()).isTrue ();
  }

  @Test
  public void testSkippedRuleSetIsNotConformant ()
  {
    // engine error on the first rule set -> second one is skipped by step 7; neither may look
    // conformant
    final StepResult <CTComputeConformanceResult> result = StepComputeConformance.execute (applyRules (TestResources.Simple.SIMPLE_VALID,
                                                                                                       "simple-runtime-error.sch",
                                                                                                       "simple.sch"),
                                                                                           List.of (TARGET));

    assertThat (result.value ().getAllStatements ()).extracting ("result")
                                                    .containsExactly (CTConformanceResult.NON_CONFORMANT,
                                                                      CTConformanceResult.NON_CONFORMANT);
  }

  @Test
  public void testEmptyApplyRulesResultSkipsTheStepButForwardsAResult ()
  {
    final CTParsedValidationSource parsed = StepParseDocument.execute (TestHelper.read (TestResources.Simple.SIMPLE_VALID))
                                                             .value ();
    final StepResult <CTComputeConformanceResult> result = StepComputeConformance.execute (new ApplyRulesResult (parsed,
                                                                                                                 new LinkedHashMap <> ()),
                                                                                           List.of (TARGET));

    assertThat (result.status ()).isEqualTo (CTStepResult.SKIPPED);
    assertThat (result.value ().isEmpty ()).isTrue ();
    assertThat (result.value ().getParsedSource ()).isSameAs (parsed);
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsExactly (StepComputeConformance.CODE_STEP_SKIPPED);
  }

  @Test
  public void testAcceptSelectorTargetsAreRejectedForNow ()
  {
    final CTConformanceTarget withSelector = new ConformanceTarget ("t", "T", List.of ("simple.sch"), "count(//x) = 0");
    final CTApplyRulesResult applied = applyRules (TestResources.Simple.SIMPLE_VALID, "simple.sch");

    assertThrows (IllegalArgumentException.class,
                  () -> StepComputeConformance.execute (applied, List.of (withSelector)));
  }
}
