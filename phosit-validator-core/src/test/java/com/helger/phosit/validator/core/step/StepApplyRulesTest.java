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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.conformatron.api.model.action.CTStepResult;
import org.conformatron.api.model.detection.CTDetection;
import org.conformatron.api.model.detection.CTDetectionList;
import org.conformatron.api.model.detection.CTStandardSeverity;
import org.conformatron.api.model.rule.CTApplyRulesResult;
import org.conformatron.api.model.rule.CTPreparedRuleSet;
import org.conformatron.api.model.source.CTParsedValidationSource;
import org.conformatron.api.model.validation.CTResolvedValidationArtifact;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;

import com.helger.collection.commons.ICommonsList;
import com.helger.phosit.validator.core.TestHelper;
import com.helger.phosit.validator.core.model.ArtifactReference;
import com.helger.phosit.validator.core.model.Detection;
import com.helger.phosit.validator.core.model.ParsedXmlSource;
import com.helger.phosit.validator.core.repo.ArtifactResolver;
import com.helger.phosit.validator.core.repo.ContentRepository;
import com.helger.phosit.validator.testdata.TestResources;

/**
 * Tests {@link StepApplyRules} (step 7) with real rule sets prepared by steps 5+6.
 */
public class StepApplyRulesTest
{

  private final ContentRepository repository = TestHelper.createRepository ();

  private @NonNull CTParsedValidationSource parse (final @NonNull URI document) throws IOException
  {
    final StepResult <ParsedXmlSource> parsed = StepParseDocument.execute (TestHelper.read (document));
    assertNotNull (parsed);
    assertTrue (parsed.isSuccess ());
    assertNotNull (parsed.value ());

    return parsed.value ();
  }

  private List <CTPreparedRuleSet> prepare (final String... references)
  {
    final StepResult <ICommonsList <CTResolvedValidationArtifact>> retrieved = StepRetrieveArtifacts.execute (new ArtifactResolver (TestResources.Simple.REPOSITORY_URI,
                                                                                                                                    true),
                                                                                                              Arrays.stream (references)
                                                                                                                    .map (ArtifactReference::of)
                                                                                                                    .toList (),
                                                                                                              "test");
    assertThat (retrieved.isSuccess ()).isTrue ();

    final StepResult <ICommonsList <CTPreparedRuleSet>> prepared = StepPrepareRules.execute (this.repository,
                                                                                             retrieved.value (),
                                                                                             "test");
    assertThat (prepared.isSuccess ()).isTrue ();
    return prepared.value ();
  }

  @Test
  public void testCleanRunAppliesAllRuleSetsInOrder () throws IOException
  {
    final var step1 = parse (TestResources.Simple.SIMPLE_VALID);
    assertNotNull (step1);

    final var step2 = prepare ("simple.xsd", "simple.sch");
    assertNotNull (step2);

    final StepResult <CTApplyRulesResult> result = StepApplyRules.execute (step1, step2, Map.of ());

    assertThat (result.isSuccess ()).isTrue ();
    assertThat (result.value ().getResultsByRuleSet ()).hasSize (2);
    assertThat (result.detections ().containsAtLeastOneError ()).isFalse ();
    // one rules-applied INFO per clean rule set, in execution order
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsExactly (StepApplyRules.CODE_RULES_APPLIED,
                                                                 StepApplyRules.CODE_RULES_APPLIED);
  }

  @Test
  public void testFindingsAreANegativeButValidResult () throws IOException
  {
    final StepResult <CTApplyRulesResult> result = StepApplyRules.execute (parse (TestResources.Simple.SCHEMATRON_INVALID),
                                                                           prepare ("simple.xsd", "simple.sch"),
                                                                           Map.of ());

    // the step succeeded even though the document has findings
    assertThat (result.isSuccess ()).isTrue ();
    assertThat (result.detections ().containsAtLeastOneError ()).isTrue ();
    // the assert id is the detection code per spec
    assertThat (result.detections ().getAll ()).extracting ("code").contains ("content-1");
  }

  @Test
  public void testSchemaViolationsAreReportedWithLocation () throws IOException
  {
    final StepResult <CTApplyRulesResult> result = StepApplyRules.execute (parse (TestResources.Simple.SCHEMA_INVALID),
                                                                           prepare ("simple.xsd"),
                                                                           Map.of ());

    assertThat (result.isSuccess ()).isTrue ();
    assertThat (result.detections ().containsAtLeastOneError ()).isTrue ();
    assertThat (result.detections ().getAll ()).extracting ("code").contains (StepApplyRules.CODE_SCHEMA_VIOLATION);
    assertThat (result.detections ().getAll ().get (0).getLocation ().getLineNumber ()).isPositive ();
  }

  @Test
  public void testEngineFailureFailsFastAndSkipsRemaining () throws IOException
  {
    final StepResult <CTApplyRulesResult> result = StepApplyRules.execute (parse (TestResources.Simple.SIMPLE_VALID),
                                                                           prepare ("simple-runtime-error.sch",
                                                                                    "simple.sch"),
                                                                           Map.of ());

    assertThat (result.isSuccess ()).isFalse ();
    assertThat (result.status ()).isEqualTo (CTStepResult.FAILURE);
    // both keys stay present: the failed one and the skipped one
    assertThat (result.value ().getResultsByRuleSet ()).hasSize (2);
    final List <CTDetectionList> lists = List.copyOf (result.value ().getResultsByRuleSet ().values ());
    assertThat (lists.get (0).getAll ()).extracting ("code").containsExactly (StepApplyRules.CODE_RULE_ENGINE_ERROR);
    assertThat (lists.get (1).getAll ()).extracting ("code").containsExactly (StepApplyRules.CODE_STEP_SKIPPED);
  }

  @Test
  public void testCustomLevelOverrideDowngradesFinding () throws IOException
  {
    // the scenario demotes the failing rule to information -> the finding is no longer an error
    final Map <String, CTStandardSeverity> overrides = overridesFor ("content-1", CTStandardSeverity.NONE);
    final StepResult <CTApplyRulesResult> result = StepApplyRules.execute (parse (TestResources.Simple.SCHEMATRON_INVALID),
                                                                           prepare ("simple.xsd", "simple.sch"),
                                                                           overrides);

    assertThat (result.isSuccess ()).isTrue ();
    assertThat (result.detections ().containsAtLeastOneError ()).isFalse ();
    final CTDetection overridden = result.detections ()
                                         .getAll ()
                                         .stream ()
                                         .filter (d -> "content-1".equals (d.getCode ()))
                                         .findFirst ()
                                         .orElseThrow ();
    assertThat (overridden.getSeverity ()).isEqualTo (CTStandardSeverity.NONE);
    // the declared severity stays auditable on the detection
    assertThat (((Detection) overridden).getOriginalSeverity ()).isEqualTo (CTStandardSeverity.ERROR);
  }

  @Test
  public void testEngineErrorAndSkipMarkersAreNeverOverridable () throws IOException
  {
    // 1.x PROCESSING_ERROR exemption, enforced structurally: overrides only reach rule findings
    final Map <String, CTStandardSeverity> overrides = overridesFor (StepApplyRules.CODE_RULE_ENGINE_ERROR,
                                                                     CTStandardSeverity.NONE);
    final StepResult <CTApplyRulesResult> result = StepApplyRules.execute (parse (TestResources.Simple.SIMPLE_VALID),
                                                                           prepare ("simple-runtime-error.sch",
                                                                                    "simple.sch"),
                                                                           overrides);

    assertThat (result.status ()).isEqualTo (CTStepResult.FAILURE);
    final CTDetection engineError = result.detections ()
                                          .getAll ()
                                          .stream ()
                                          .filter (d -> StepApplyRules.CODE_RULE_ENGINE_ERROR.equals (d.getCode ()))
                                          .findFirst ()
                                          .orElseThrow ();
    assertThat (engineError.getSeverity ()).isEqualTo (CTStandardSeverity.ERROR);
    assertThat (((Detection) engineError).getOriginalSeverity ()).isNull ();
  }

  private static Map <String, CTStandardSeverity> overridesFor (final String code, final CTStandardSeverity severity)
  {
    return Map.of (code, severity);
  }

  @Test
  public void testNoRuleSetsSkipsTheStep () throws IOException
  {
    final StepResult <CTApplyRulesResult> result = StepApplyRules.execute (parse (TestResources.Simple.SIMPLE_VALID),
                                                                           List.of (),
                                                                           Map.of ());

    assertThat (result.status ()).isEqualTo (CTStepResult.SKIPPED);
    assertThat (result.value ().getResultsByRuleSet ()).isEmpty ();
    assertThat (result.detections ().getAll ()).extracting ("code").containsExactly (StepApplyRules.CODE_STEP_SKIPPED);
  }
}
