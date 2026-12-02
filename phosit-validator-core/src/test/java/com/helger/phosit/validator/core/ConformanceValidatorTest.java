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

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.util.List;

import org.conformatron.api.model.action.CTActionType;
import org.conformatron.api.model.conformance.CTDecision;
import org.junit.jupiter.api.Test;

import com.helger.phosit.validator.core.config.ScenarioSet;
import com.helger.phosit.validator.core.model.ReadResource;
import com.helger.phosit.validator.core.report.CVRProfile;
import com.helger.phosit.validator.testdata.TestResources;

/**
 * The engine as a whole: every path a run can take ends in a verdict and in a report that satisfies
 * the CVR profile.
 * <p>
 * The step actions have their own tests, and {@code CvrUnhappyPathTest} checks what the report of a
 * cancelled run looks like in detail. What is checked here is the engine's own contribution: that
 * it composes the steps in order, stops at the first one that does not succeed, and still returns a
 * result instead of throwing.
 * </p>
 */
public class ConformanceValidatorTest
{

  private static ValidationResult validate (final URI scenarios, final URI document)
  {
    final ScenarioSet configuration = TestHelper.load (scenarios);
    // the shared test repository lives inside an archive, so this engine is allowed to resolve into
    // one
    return new ConformanceValidator (configuration.scenarios (), true).validate (TestHelper.read (document));
  }

  /**
   * Every run must produce a report that is a CVR — a cancelled one included (partial CVR,
   * ADR-004).
   */
  private static void assertReportIsAValidCvr (final ValidationResult result) throws Exception
  {
    final ByteArrayOutputStream out = new ByteArrayOutputStream ();
    result.writeCVR (out);
    final var validation = CVRProfile.validate (ReadResource.of ("run.xml", out.toByteArray ()));
    assertThat (validation.containsNoError ()).isTrue ();
  }

  @Test
  public void testTheIdsOfTheAppliedArtifactsAreInTheReport () throws Exception
  {
    // the ids are declared in the configuration, and the report names its subjects by them: the
    // scenario in steps
    // 3 and 4, each artifact in steps 5 and 6, the conformance target in step 8
    final ValidationResult result = validate (TestResources.Simple.SCENARIOS_WRITTEN_FOR_2_0,
                                              TestResources.Simple.SIMPLE_VALID);
    final ByteArrayOutputStream out = new ByteArrayOutputStream ();
    result.writeCVR (out);
    final String cvr = out.toString (java.nio.charset.StandardCharsets.UTF_8);

    assertThat (result.isCompleted ()).isTrue ();
    assertThat (cvr).contains ("cvr:scenario-id=\"org.kosit.validator.test:simple:1.0.0\"")
                    .contains ("cvr:artifact-id=\"org.kosit.validator.test:simple-xsd:1.0.0\"")
                    .contains ("cvr:artifact-id=\"org.kosit.validator.test:simple-rules:1.0.0:compiled\"")
                    .contains ("cvr:target-id=\"org.kosit.validator.test:simple:1.0.0\"");
    // the location keeps pointing at the artifact, so a consumer still knows what to fetch
    assertThat (cvr).contains ("<location href=\"simple.xsd\"").contains ("<location href=\"simple.xsl\"");
    // the display name is untouched - it is what people read, not what identifies
    assertThat (result.getSelectedScenarioName ()).isEqualTo ("Simple");
    assertReportIsAValidCvr (result);
  }

  @Test
  public void testAConfigurationWithoutIdsIsStillReportedByNameAndLocation () throws Exception
  {
    // the switch to ids may not change a report of a configuration that declares none - that is
    // what keeps the
    // ad hoc scenarios and the configurations of the standards reporting as before
    final ValidationResult result = validate (TestResources.Simple.SCENARIOS_WITH_SCH,
                                              TestResources.Simple.SIMPLE_VALID);
    final ByteArrayOutputStream out = new ByteArrayOutputStream ();
    result.writeCVR (out);
    final String cvr = out.toString (java.nio.charset.StandardCharsets.UTF_8);

    assertThat (cvr).contains ("cvr:scenario-id=\"Simple\"")
                    .contains ("cvr:artifact-id=\"simple.sch\"")
                    .contains ("cvr:artifact-id=\"simple.xsd\"")
                    .contains ("cvr:target-id=\"Simple\"");
  }

  @Test
  public void testTheCallerMayNameTheScenarioByItsId ()
  {
    // the report names the scenario by its id, so handing that id back has to select the same
    // scenario
    final ValidationResult result = validateWithScenarioId (TestResources.Simple.SCENARIOS_WRITTEN_FOR_2_0,
                                                            TestResources.Simple.SIMPLE_VALID,
                                                            "org.kosit.validator.test:simple:1.0.0");

    assertThat (result.isCompleted ()).isTrue ();
    assertThat (result.getSelectedScenarioName ()).isEqualTo ("Simple");
  }

  @Test
  public void testEachArtifactIsRetrievedFromTheRepositoryItNames () throws Exception
  {
    // the schema lies under standard/, the rule set under national/, and neither file exists
    // anywhere else in the
    // test repository - a run that completes therefore proves both were fetched where the resource
    // says
    final ValidationResult result = validate (TestResources.Simple.SCENARIOS_V3_REPOSITORIES,
                                              TestResources.Simple.SIMPLE_VALID);
    final ByteArrayOutputStream out = new ByteArrayOutputStream ();
    result.writeCVR (out);
    final String cvr = out.toString (java.nio.charset.StandardCharsets.UTF_8);

    assertThat (result.isCompleted ()).isTrue ();
    assertThat (result.isConformant ()).isTrue ();
    assertThat (cvr).contains ("<location href=\"standard-schema.xsd\"")
                    .contains ("<location href=\"national-rules.xsl\"");
    assertReportIsAValidCvr (result);
  }

  @Test
  public void testTheDescriptionOfASeverityOverrideIsInTheReport () throws Exception
  {
    // why and since when a rule has another severity than in its specification is part of the
    // scenario the step
    // select-scenario embeds, so a reader of the report finds it next to the override
    final ValidationResult result = validate (TestResources.Simple.SCENARIOS_V3_REPOSITORIES,
                                              TestResources.Simple.SIMPLE_VALID);
    final ByteArrayOutputStream out = new ByteArrayOutputStream ();
    result.writeCVR (out);

    assertThat (out.toString (java.nio.charset.StandardCharsets.UTF_8)).contains ("<description>Since 2026-11-13 a warning instead of an error: the sample marks rejected content on purpose.</description>")
                                                                       .contains ("<rules>rejected</rules>");
    assertReportIsAValidCvr (result);
  }

  @Test
  public void testAConformantDocumentIsAccepted () throws Exception
  {
    final ValidationResult result = validate (TestResources.Simple.SCENARIOS_WITH_SCH,
                                              TestResources.Simple.SIMPLE_VALID);

    assertThat (result.isCompleted ()).isTrue ();
    assertThat (result.getCancelledAt ()).isNull ();
    assertThat (result.isConformant ()).isTrue ();
    assertThat (result.getDecision ()).isEqualTo (CTDecision.ACCEPT);
    assertThat (result.getSelectedScenarioName ()).isEqualTo ("Simple");
    assertThat (result.getProcessingErrors ()).isEmpty ();
    // step 7 ran every rule set the scenario declares
    assertThat (result.getFindingsByRuleSet ()).isNotEmpty ();
    assertReportIsAValidCvr (result);
  }

  @Test
  public void testARuleViolationIsRejectedButTheRunCompletes () throws Exception
  {
    final ValidationResult result = validate (TestResources.Simple.SCENARIOS_WITH_SCH,
                                              TestResources.Simple.SCHEMATRON_INVALID);

    // the rules were applied — the run is complete, the document is not conformant
    assertThat (result.isCompleted ()).isTrue ();
    assertThat (result.isConformant ()).isFalse ();
    assertThat (result.getDecision ()).isEqualTo (CTDecision.REJECT);
    assertThat (result.getRationale ()).contains ("non-conformant");
    assertReportIsAValidCvr (result);
  }

  @Test
  public void testAnUnparseableDocumentCancelsAtStepTwo () throws Exception
  {
    final ValidationResult result = validate (TestResources.Simple.SCENARIOS_WITH_SCH,
                                              TestResources.Simple.NOT_WELLFORMED);

    assertThat (result.isCompleted ()).isFalse ();
    assertThat (result.getCancelledAt ()).isEqualTo (CTActionType.PARSE_DOCUMENT);
    assertThat (result.getDecision ()).isEqualTo (CTDecision.REJECT);
    assertThat (result.getRationale ()).contains (CTActionType.PARSE_DOCUMENT.getName ());
    // the steps after the cancellation did not run, so there is nothing keyed by a rule set
    assertThat (result.getFindingsByRuleSet ()).isEmpty ();
    assertThat (result.getSelectedScenarioName ()).isNull ();
    assertReportIsAValidCvr (result);
  }

  @Test
  public void testADocumentWithoutAScenarioCancelsAtStepThree () throws Exception
  {
    final ValidationResult result = validate (TestResources.Simple.SCENARIOS_WITH_SCH, TestResources.Simple.UNKNOWN);

    assertThat (result.getCancelledAt ()).isEqualTo (CTActionType.DETECT_SCENARIOS);
    assertThat (result.getDecision ()).isEqualTo (CTDecision.REJECT);
    assertThat (result.getSelectedScenarioName ()).isNull ();
    assertReportIsAValidCvr (result);
  }

  @Test
  public void testAnAmbiguousScenarioCancelsAtStepFour () throws Exception
  {
    final ValidationResult result = validate (TestResources.Simple.SCENARIOS_AMBIGUOUS,
                                              TestResources.Simple.SIMPLE_VALID);

    assertThat (result.getCancelledAt ()).isEqualTo (CTActionType.SELECT_SCENARIO);
    assertThat (result.getDecision ()).isEqualTo (CTDecision.REJECT);
    assertReportIsAValidCvr (result);
  }

  @Test
  public void testTheCallerCanFixTheScenario ()
  {
    final ScenarioSet configuration = TestHelper.load (TestResources.Simple.SCENARIOS_AMBIGUOUS);
    final ConformanceValidator engine = new ConformanceValidator (configuration.scenarios (), true);

    // the same document that is ambiguous when detected completes when the caller names the
    // scenario
    final ValidationResult result = engine.validate (TestHelper.read (TestResources.Simple.SIMPLE_VALID), "Simple");

    assertThat (result.getSelectedScenarioName ()).isEqualTo ("Simple");
    assertThat (result.isCompleted ()).isTrue ();
  }

  @Test
  public void testAnUnknownScenarioNameIsAnError ()
  {
    final ValidationResult result = validateWithScenarioId (TestResources.Simple.SCENARIOS_WITH_SCH,
                                                            TestResources.Simple.SIMPLE_VALID,
                                                            "does-not-exist");

    assertThat (result.getCancelledAt ()).isEqualTo (CTActionType.DETECT_SCENARIOS);
    assertThat (result.getDecision ()).isEqualTo (CTDecision.REJECT);
  }

  private static ValidationResult validateWithScenarioId (final URI scenarios,
                                                          final URI document,
                                                          final String scenarioId)
  {
    final ScenarioSet configuration = TestHelper.load (scenarios);
    return new ConformanceValidator (configuration.scenarios (), true).validate (TestHelper.read (document),
                                                                                 scenarioId);
  }

  @Test
  public void testTheEngineNeedsAConfiguration ()
  {
    assertThat (org.assertj.core.api.Assertions.catchThrowable ( () -> new ConformanceValidator (List.of (), false)))
                                                                                                                     .isInstanceOf (IllegalArgumentException.class);
  }

  @Test
  public void testTheEngineNamesItselfInTheReportAndTheCallerMayOverrideIt () throws Exception
  {
    final ScenarioSet configuration = TestHelper.load (TestResources.Simple.SCENARIOS_WITH_SCH);
    final ConformanceValidator engine = new ConformanceValidator (configuration.scenarios (), true);

    // nobody tells the engine who it is: it answers for the validator it is part of
    assertThat (engine.getName ()).isEqualTo ("phosit Validator");
    assertThat (engine.getVersion ()).isNotBlank ();
    assertThat (cvrOf (engine.validate (TestHelper.read (TestResources.Simple.SIMPLE_VALID)))).contains ("<validator name=\"phosit Validator\"");

    // an application that embeds the engine may state its own identity, and the report then names
    // it
    engine.setEngineInformation ("TestEngine", "TestVersion");
    assertThat (cvrOf (engine.validate (TestHelper.read (TestResources.Simple.SIMPLE_VALID)))).contains ("<validator name=\"TestEngine\" version=\"TestVersion\"");
  }

  private static String cvrOf (final ValidationResult result) throws Exception
  {
    final ByteArrayOutputStream out = new ByteArrayOutputStream ();
    result.writeCVR (out);
    return out.toString (java.nio.charset.StandardCharsets.UTF_8);
  }
}
