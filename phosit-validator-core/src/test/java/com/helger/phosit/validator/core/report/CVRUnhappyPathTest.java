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
package com.helger.phosit.validator.core.report;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import org.conformatron.api.model.action.CTActionType;
import org.conformatron.api.model.rule.CTApplyRulesResult;
import org.conformatron.api.model.rule.CTPreparedRuleSet;
import org.conformatron.api.model.validation.CTResolvedValidationArtifact;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import com.helger.collection.commons.ICommonsList;
import com.helger.phosit.validator.core.ConformanceValidator;
import com.helger.phosit.validator.core.TestHelper;
import com.helger.phosit.validator.core.ValidationResult;
import com.helger.phosit.validator.core.config.ScenarioMatch;
import com.helger.phosit.validator.core.config.ScenarioSet;
import com.helger.phosit.validator.core.model.ArtifactReference;
import com.helger.phosit.validator.core.model.ParsedXmlSource;
import com.helger.phosit.validator.core.repo.ArtifactResolver;
import com.helger.phosit.validator.core.step.StepApplyRules;
import com.helger.phosit.validator.core.step.StepDecision;
import com.helger.phosit.validator.core.step.StepDetectScenarios;
import com.helger.phosit.validator.core.step.StepParseDocument;
import com.helger.phosit.validator.core.step.StepPrepareRules;
import com.helger.phosit.validator.core.step.StepResult;
import com.helger.phosit.validator.core.step.StepRetrieveArtifacts;
import com.helger.phosit.validator.core.step.StepSelectScenario;
import com.helger.phosit.validator.core.xml.XMLSecurity;
import com.helger.phosit.validator.testdata.TestResources;
import com.helger.phosit.validator.xvrl.CXVRL;

/**
 * One test per way the pipeline can be cancelled, checking what the <b>report</b> looks like — the
 * step specs define a failure path for every step and require a partial CVR to be emitted, so each
 * of those paths needs a report that a consumer can act on. The action-level tests already cover
 * that the steps detect their failures; what is easy to get wrong, and invisible without these
 * tests, is the report: a cancelled run that looks conformant, a failing step whose digest says
 * {@code valid="true"}, a document echoed back after it failed to parse.
 * <p>
 * Every test asserts the same contract via {@link #assertCancelledAt}, so a new failure path only
 * has to say where it cancels and with which code.
 * </p>
 */
public class CVRUnhappyPathTest
{

  private static final String NS = CXVRL.NAMESPACE_URI;

  private static final String NS_CVR = CVRProfile.NAMESPACE_URI;

  private final CVRWriter writer = new CVRWriter ("KoSIT XML Validator (canonical pipeline)", "2.0.0-SNAPSHOT");

  /**
   * Runs the canonical pipeline until it cancels and hands back whatever was reached — through the
   * engine, so that these tests check the report of a real run rather than of a cascade rebuilt in
   * the test.
   */
  private ValidationResult run (final URI scenarios, final URI document, final String requestedScenarioId)
  {
    final ScenarioSet configuration = TestHelper.load (scenarios);
    // the shared test repository lives inside an archive, so this engine is allowed to resolve into
    // one
    // the identity is pinned: the expected reports are committed, and the engine's own version
    // changes with
    // every release
    return new ConformanceValidator (configuration.scenarios (), true).setEngineInformation ("TestEngine",
                                                                                             "TestVersion")
                                                                      .validate (TestHelper.read (document),
                                                                                 requestedScenarioId);
  }

  /**
   * Runs steps 2–4 against a working configuration and then feeds step 5 the given artifact
   * references directly.
   * <p>
   * This deliberately bypasses {@code ScenarioSet.load}: the legacy {@code ConfigurationLoader}
   * resolves and compiles every scenario resource eagerly at load time and throws
   * {@link IllegalStateException} when that fails ({@code ContentRepository}). A configuration with
   * a missing or non-compiling rule set therefore never reaches step 5 or 6 at all — their spec'd
   * failure paths are unreachable through the normal entry point, and no partial CVR is produced
   * for them. Until artifact resolution and rule preparation belong to the pipeline alone, the only
   * way to exercise those reports is to call the steps directly.
   * </p>
   */
  private ValidationResult runWithReferences (final URI document, final String... references)
  {
    assertThat (document).isNotNull ();
    assertThat (references).isNotNull ().doesNotContainNull ();

    final ScenarioSet configuration = TestHelper.load (TestResources.Simple.SCENARIOS_WITH_SCH);
    final StepResult <ParsedXmlSource> parsed = StepParseDocument.execute (TestHelper.read (document));
    assertThat (parsed.isSuccess ()).isTrue ();

    final StepResult <ICommonsList <ScenarioMatch>> detected = StepDetectScenarios.execute (configuration.scenarios (),
                                                                                            parsed.value (),
                                                                                            null);
    assertThat (detected.isSuccess ()).isTrue ();

    final StepResult <ICommonsList <ScenarioMatch>> selected = StepSelectScenario.execute (detected.value ());
    assertThat (selected.isSuccess ()).isTrue ();

    // the name of the parsed source, exactly like the pipeline does it: URI.getPath() is null for
    // the opaque
    // "jar:" URIs the test data has when the build packaged it, and a detection without a location
    // does not build
    final StepResult <ICommonsList <CTResolvedValidationArtifact>> retrieved = StepRetrieveArtifacts.execute (new ArtifactResolver (TestResources.Simple.REPOSITORY_URI,
                                                                                                                                    true),
                                                                                                              Arrays.stream (references)
                                                                                                                    .map (ArtifactReference::of)
                                                                                                                    .toList (),
                                                                                                              parsed.value ()
                                                                                                                    .getSource ()
                                                                                                                    .getName ());
    if (!retrieved.isSuccess ())
    {
      return new ValidationResult (this.writer, parsed, detected, selected, retrieved, null, null, null);
    }

    final StepResult <ICommonsList <CTPreparedRuleSet>> prepared = StepPrepareRules.execute (configuration.scenarios ()
                                                                                                          .get (0)
                                                                                                          .getRepository (),
                                                                                             retrieved.value (),
                                                                                             "test");
    if (!prepared.isSuccess ())
    {
      return new ValidationResult (this.writer, parsed, detected, selected, retrieved, prepared, null, null);
    }

    final StepResult <CTApplyRulesResult> applied = StepApplyRules.execute (parsed.value (),
                                                                            prepared.value (),
                                                                            selected.value ()
                                                                                    .get (0)
                                                                                    .getScenario ()
                                                                                    .getSeverityOverrides ());
    return new ValidationResult (this.writer, parsed, detected, selected, retrieved, prepared, applied, null);
  }

  private Document serialize (final ValidationResult results, final String exampleName) throws Exception
  {
    try (final ByteArrayOutputStream out = new ByteArrayOutputStream ())
    {
      this.writer.write (results, out);

      return XMLSecurity.createDocumentBuilder ().parse (new ByteArrayInputStream (out.toByteArray ()));
    }
  }

  private Document serialize (final URI scenarios,
                              final URI document,
                              final String requestedScenarioId,
                              final String exampleName) throws Exception
  {
    try (final ByteArrayOutputStream out = new ByteArrayOutputStream ())
    {
      this.writer.write (run (scenarios, document, requestedScenarioId), out);

      // CVR is a profile of XVRL: a report that does not satisfy the profile is not a CVR report
      CVRAssert.assertValidCvr (exampleName, out.toByteArray ());

      // a broken report would already fail here
      return XMLSecurity.createDocumentBuilder ().parse (new ByteArrayInputStream (out.toByteArray ()));
    }
  }

  private static List <Element> reports (final Document cvr)
  {
    final NodeList nodes = cvr.getElementsByTagNameNS (NS, "report");
    return IntStream.range (0, nodes.getLength ()).mapToObj (i -> (Element) nodes.item (i)).toList ();
  }

  private static String creator (final Element report)
  {
    return ((Element) report.getElementsByTagNameNS (NS, "creator").item (0)).getAttribute ("name");
  }

  private static Element digest (final Element report)
  {
    return (Element) report.getElementsByTagNameNS (NS, "digest").item (0);
  }

  /**
   * The contract every cancelled run has to satisfy, per the step specs: the run says it was
   * cancelled and is not conformant, the failing step is the last thing in the report (nothing
   * after a cancellation), its digest reports the error rather than claiming validity, and the
   * detection carries the code the spec names for that path. Steps before the failure stay in the
   * report and stay valid — that is what makes a partial CVR diagnostic.
   *
   * @param cvr
   *        the serialized report
   * @param failingStep
   *        the step expected to cancel
   * @param expectedCode
   *        the detection code the spec names for this path
   */
  private static void assertCancelledAt (final Document cvr, final CTActionType failingStep, final String expectedCode)
  {
    final Element root = cvr.getDocumentElement ();
    assertThat (root.getAttributeNS (NS_CVR, "status")).as ("run status").isEqualTo ("CANCELLED");
    assertThat (root.getAttributeNS (NS_CVR, "conformant")).as ("a cancelled run must never look conformant")
                                                           .isEqualTo ("false");

    final List <Element> reports = reports (cvr);
    assertThat (reports).as ("the report must not be empty").hasSizeGreaterThanOrEqualTo (2);
    // step 9 always runs, so the last report is the decision — and a cancelled run is always
    // rejected
    final Element decision = reports.get (reports.size () - 1);
    assertThat (creator (decision)).as ("the decision is the last report").isEqualTo (StepDecision.STEP_NAME);
    assertThat (digest (decision).getAttribute ("error-codes")).contains (StepDecision.CODE_REJECT);
    final Element verdict = (Element) decision.getElementsByTagNameNS (NS, "detection").item (0);
    assertThat (verdict.getAttributeNS (NS_CVR, "decision")).isEqualTo ("REJECT");
    assertThat (verdict.getElementsByTagNameNS (NS, "message").item (0).getTextContent ()).as (
                                                                                               "the rationale names the cancelling step")
                                                                                          .contains (failingStep.getName ());

    // the failing step is the last one that did real work — nothing else runs after a cancellation
    final Element last = reports.get (reports.size () - 2);
    assertThat (creator (last)).as ("the failing step is the last step before the decision")
                               .isEqualTo (failingStep.getName ());

    assertThat (digest (last).getAttribute ("valid")).as ("the failing step's digest").isEqualTo ("false");
    assertThat (Integer.parseInt (digest (last).getAttribute ("error-count"))).as ("errors counted").isPositive ();
    assertThat (digest (last).getAttribute ("error-codes")).as ("error codes listed for triage")
                                                           .contains (expectedCode);

    final NodeList detections = last.getElementsByTagNameNS (NS, "detection");
    assertThat (IntStream.range (0, detections.getLength ())
                         .mapToObj (i -> ((Element) detections.item (i)).getAttribute ("code"))).as ("the spec's code for this path")
                                                                                                .contains (expectedCode);

    // every step before the failure ran cleanly and stays in the report
    for (final Element earlier : reports.subList (0, reports.size () - 2))
    {
      assertThat (digest (earlier).getAttribute ("valid")).as ("earlier step " + creator (earlier)).isEqualTo ("true");
    }
  }

  @Test
  public void step2NotWellformed () throws Exception
  {
    final Document cvr = serialize (TestResources.Simple.SCENARIOS_WITH_SCH,
                                    TestResources.Simple.NOT_WELLFORMED,
                                    null,
                                    "step2-not-wellformed.xml");

    assertCancelledAt (cvr, CTActionType.PARSE_DOCUMENT, StepParseDocument.CODE_NOT_WELLFORMED);
    // security: content that failed to parse is never echoed back into the report
    final NodeList messages = cvr.getElementsByTagNameNS (NS, "message");
    for (int i = 0; i < messages.getLength (); i++)
    {
      assertThat (((Element) messages.item (i)).getAttributeNS (NS_CVR, "mime-type")).isEmpty ();
    }
  }

  @Test
  public void step3NoScenarioMatches () throws Exception
  {
    final Document cvr = serialize (TestResources.Simple.SCENARIOS_WITH_SCH,
                                    TestResources.Simple.UNKNOWN,
                                    null,
                                    "step3-no-scenario-matched.xml");

    assertCancelledAt (cvr, CTActionType.DETECT_SCENARIOS, StepDetectScenarios.CODE_NO_SCENARIO_MATCHED);
    // without a scenario there is nothing to identify or locate
    final Element detection = (Element) reports (cvr).get (1).getElementsByTagNameNS (NS, "detection").item (0);
    assertThat (detection.hasAttributeNS (NS_CVR, "scenario-id")).isFalse ();
    assertThat (detection.getElementsByTagNameNS (NS, "location").getLength ()).isZero ();
  }

  @Test
  public void step3MatchExpressionCanNotBeEvaluated () throws Exception
  {
    final Document cvr = serialize (TestResources.Simple.SCENARIOS_MATCH_ERROR,
                                    TestResources.Simple.SIMPLE_VALID,
                                    null,
                                    "step3-scenario-match-error.xml");

    assertCancelledAt (cvr, CTActionType.DETECT_SCENARIOS, StepDetectScenarios.CODE_SCENARIO_MATCH_ERROR);
    // the scenario whose expression failed belongs in the message, otherwise the author can not
    // find it
    final Element failing = reports (cvr).get (reports (cvr).size () - 2);
    assertThat (failing.getElementsByTagNameNS (NS, "message").item (0).getTextContent ()).contains ("Simple");
  }

  @Test
  public void step3RequestedScenarioIsUnknown () throws Exception
  {
    final Document cvr = serialize (TestResources.Simple.SCENARIOS_WITH_SCH,
                                    TestResources.Simple.SIMPLE_VALID,
                                    "no-such-scenario",
                                    "step3-scenario-unknown-id.xml");

    assertCancelledAt (cvr, CTActionType.DETECT_SCENARIOS, StepDetectScenarios.CODE_SCENARIO_UNKNOWN_ID);
    // the requested id belongs in the message so the caller sees what was asked for
    final Element failing = reports (cvr).get (reports (cvr).size () - 2);
    assertThat (failing.getElementsByTagNameNS (NS, "message").item (0).getTextContent ()).contains (
                                                                                                     "no-such-scenario");
  }

  @Test
  public void step4ScenarioIsAmbiguous () throws Exception
  {
    final Document cvr = serialize (TestResources.Simple.SCENARIOS_AMBIGUOUS,
                                    TestResources.Simple.SIMPLE_VALID,
                                    null,
                                    "step4-scenario-ambiguous.xml");

    assertCancelledAt (cvr, CTActionType.SELECT_SCENARIO, StepSelectScenario.CODE_SCENARIO_AMBIGUOUS);
    // detection succeeded and reported both candidates — the ambiguity is a selection problem, not
    // a detection one
    assertThat (reports (cvr).get (1).getElementsByTagNameNS (NS, "detection").getLength ()).isEqualTo (2);
  }

  @Test
  public void step5ArtifactIsMissing () throws Exception
  {
    final Document cvr = serialize (runWithReferences (TestResources.Simple.SIMPLE_VALID,
                                                       "simple.xsd",
                                                       "does-not-exist.sch"), "step5-artifact-missing.xml");

    assertCancelledAt (cvr, CTActionType.RETRIEVE_ARTIFACTS, StepRetrieveArtifacts.CODE_ARTIFACT_MISSING);
    // knowing *which* artifact is missing is the whole point, so it is named and located on the
    // detection
    final Element failing = lastDetectionWithCode (cvr, StepRetrieveArtifacts.CODE_ARTIFACT_MISSING);
    assertThat (failing.getAttributeNS (NS_CVR, "artifact-id")).contains ("does-not-exist.sch");
    final Element location = (Element) failing.getElementsByTagNameNS (NS, "location").item (0);
    assertThat (location.getAttribute ("href")).contains ("does-not-exist.sch");
  }

  @Test
  public void step6RulesDoNotCompile () throws Exception
  {
    final Document cvr = serialize (runWithReferences (TestResources.Simple.SIMPLE_VALID, "does-not-compile.sch"),
                                    "step6-rule-prepare-error.xml");

    assertCancelledAt (cvr, CTActionType.PREPARE_RULES, StepPrepareRules.CODE_RULE_PREPARE_ERROR);
    // the artifact was retrieved fine — the failure is in preparing it, and the report separates
    // the two
    assertThat (creator (reports (cvr).get (3))).isEqualTo (CTActionType.RETRIEVE_ARTIFACTS.getName ());
    assertThat (digest (reports (cvr).get (3)).getAttribute ("valid")).isEqualTo ("true");
  }

  @Test
  public void step7RuleEngineFails () throws Exception
  {
    final Document cvr = serialize (TestResources.Simple.SCENARIOS_ENGINE_ERROR,
                                    TestResources.Simple.SIMPLE_VALID,
                                    null,
                                    "step7-rule-engine-error.xml");

    assertCancelledAt (cvr, CTActionType.APPLY_RULES, StepApplyRules.CODE_RULE_ENGINE_ERROR);
    // an engine error is not a finding: it cancels, and conformance is never computed
    assertThat (reports (cvr)).extracting (CVRUnhappyPathTest::creator)
                              .doesNotContain (CTActionType.COMPUTE_CONFORMANCE.getName ());
  }

  private static Element lastDetectionWithCode (final Document cvr, final String code)
  {
    final NodeList detections = cvr.getElementsByTagNameNS (NS, "detection");
    Element ret = null;
    for (int i = 0; i < detections.getLength (); i++)
    {
      final Element detection = (Element) detections.item (i);
      if (code.equals (detection.getAttribute ("code")))
      {
        ret = detection;
      }
    }
    assertThat (ret).as ("a detection with code " + code).isNotNull ();
    return ret;
  }
}
