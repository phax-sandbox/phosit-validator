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

import java.util.List;

import org.conformatron.api.model.action.CTStepResult;
import org.conformatron.api.model.detection.CTStandardSeverity;
import org.junit.jupiter.api.Test;

import com.helger.collection.commons.ICommonsList;
import com.helger.phosit.validator.core.TestHelper;
import com.helger.phosit.validator.core.config.Scenario;
import com.helger.phosit.validator.core.config.ScenarioMatch;
import com.helger.phosit.validator.core.model.ParsedXmlSource;
import com.helger.phosit.validator.testdata.TestResources;

/**
 * Tests {@link StepDetectScenarios} (step 3) and {@link StepSelectScenario} (step 4).
 */
public class StepSelectScenarioTest
{

  /**
   * Casts the text of the first child to an integer; in simple.xml that text is "asldkfj", so it
   * fails at runtime.
   */
  private static final String MATCH_FAILING_AT_RUNTIME = "xs:integer(/*/*[1]) = 1";

  private static ParsedXmlSource parseSimple ()
  {
    // step 2 as the engine runs it; detection wraps the DOM into the model of the processor it is
    // given
    return StepParseDocument.execute (TestHelper.read (TestResources.Simple.SIMPLE_VALID)).value ();
  }

  private static Scenario createScenario (final String name, final String match)
  {
    return TestHelper.createScenario (name, match);
  }

  private static List <Scenario> detect (final Scenario... scenarios)
  {
    return List.of (scenarios);
  }

  private static ScenarioMatch match (final String name)
  {
    return new ScenarioMatch (createScenario (name, "/*"), false, parseSimple ());
  }

  // --- step 3: DETECT_SCENARIOS ---

  @Test
  public void testDetectAcceptsDomParsedContentViaWrapping ()
  {
    // the step-2 reference action produces a DOM source; a configured processor wraps it for the
    // XPath matching
    final StepResult <ParsedXmlSource> parsed = StepParseDocument.execute (TestHelper.read (TestResources.Simple.SIMPLE_VALID));

    final StepResult <ICommonsList <ScenarioMatch>> result = StepDetectScenarios.execute (detect (createScenario ("simple",
                                                                                                                  "/*")),
                                                                                          parsed.value (),
                                                                                          null);

    assertThat (result.isSuccess ()).isTrue ();
    assertThat (result.value ()).hasSize (1);
    assertThat (result.value ().get (0).getScenarioID ()).isEqualTo ("simple");
  }

  @Test
  public void testDetectRequiresXdmNodeContent ()
  {
    assertThrows (NullPointerException.class,
                  () -> StepDetectScenarios.execute (detect (createScenario ("simple", "/*")), null, null));
  }

  @Test
  public void testDetectNeedsScenarios ()
  {
    assertThrows (IllegalArgumentException.class, () -> StepDetectScenarios.execute (List.of (), parseSimple (), null));
  }

  @Test
  public void testDetectSingleMatch ()
  {
    final StepResult <ICommonsList <ScenarioMatch>> result = StepDetectScenarios.execute (detect (createScenario ("simple",
                                                                                                                  "/*")),
                                                                                          parseSimple (),
                                                                                          null);

    assertThat (result.isSuccess ()).isTrue ();
    assertThat (result.value ()).hasSize (1);
    assertThat (result.value ().get (0).getScenarioID ()).isEqualTo ("simple");
    assertThat (result.value ().get (0).isUserSelected ()).isFalse ();
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsExactly (StepDetectScenarios.CODE_SCENARIO_MATCHED);
  }

  @Test
  public void testDetectNoMatchFails ()
  {
    final StepResult <ICommonsList <ScenarioMatch>> result = StepDetectScenarios.execute (detect (createScenario ("other",
                                                                                                                  "/no-such-element")),
                                                                                          parseSimple (),
                                                                                          null);

    assertThat (result.isSuccess ()).isFalse ();
    assertThat (result.status ()).isEqualTo (CTStepResult.FAILURE);
    assertThat (result.value ()).isEmpty ();
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsExactly (StepDetectScenarios.CODE_NO_SCENARIO_MATCHED);
    assertThat (result.detections ().getWorstSeverity ().getNumericLevel ()).isEqualTo (CTStandardSeverity.ERROR
                                                                                                                .getNumericLevel ());
  }

  @Test
  public void testAMatchThatCannotBeEvaluatedCancelsInsteadOfCountingAsNoMatch ()
  {
    // the expression compiles - it is checked when the configuration is loaded - and only fails
    // over this document
    final StepResult <ICommonsList <ScenarioMatch>> result = StepDetectScenarios.execute (detect (createScenario ("broken",
                                                                                                                  MATCH_FAILING_AT_RUNTIME)),
                                                                                          parseSimple (),
                                                                                          null);

    assertThat (result.isSuccess ()).isFalse ();
    assertThat (result.status ()).isEqualTo (CTStepResult.FAILURE);
    assertThat (result.value ()).isEmpty ();
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsExactly (StepDetectScenarios.CODE_SCENARIO_MATCH_ERROR);
    assertThat (result.detections ().getWorstSeverity ().getNumericLevel ()).isEqualTo (CTStandardSeverity.ERROR
                                                                                                                .getNumericLevel ());
    assertThat (result.detections ().getAll ().get (0).getText ().getDisplayTextLocaleIndependent ()).contains (
                                                                                                                "broken");
  }

  @Test
  public void testAFailedMatchDoesNotLetAnotherScenarioTakeOver ()
  {
    // the regression this guards: "could not tell" used to read as "does not apply", so the
    // document was validated
    // against the next scenario - a verdict from a question the engine never answered, with nothing
    // in the report
    final StepResult <ICommonsList <ScenarioMatch>> result = StepDetectScenarios.execute (detect (createScenario ("broken",
                                                                                                                  MATCH_FAILING_AT_RUNTIME),
                                                                                                  createScenario ("simple",
                                                                                                                  "/*")),
                                                                                          parseSimple (),
                                                                                          null);

    assertThat (result.isSuccess ()).isFalse ();
    assertThat (result.value ()).isEmpty ();
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsExactly (StepDetectScenarios.CODE_SCENARIO_MATCH_ERROR);
  }

  @Test
  public void testEveryBrokenMatchIsReportedNotJustTheFirst ()
  {
    final StepResult <ICommonsList <ScenarioMatch>> result = StepDetectScenarios.execute (detect (createScenario ("broken-1",
                                                                                                                  MATCH_FAILING_AT_RUNTIME),
                                                                                                  createScenario ("broken-2",
                                                                                                                  MATCH_FAILING_AT_RUNTIME)),
                                                                                          parseSimple (),
                                                                                          null);

    assertThat (result.isSuccess ()).isFalse ();
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsExactly (StepDetectScenarios.CODE_SCENARIO_MATCH_ERROR,
                                                                 StepDetectScenarios.CODE_SCENARIO_MATCH_ERROR);
    final List <String> texts = result.detections ()
                                      .getAll ()
                                      .stream ()
                                      .map (d -> d.getText ().getDisplayTextLocaleIndependent ())
                                      .toList ();
    assertThat (texts).anySatisfy (t -> assertThat (t).contains ("broken-1"))
                      .anySatisfy (t -> assertThat (t).contains ("broken-2"));
  }

  @Test
  public void testDetectMultipleMatches ()
  {
    final StepResult <ICommonsList <ScenarioMatch>> result = StepDetectScenarios.execute (detect (createScenario ("first",
                                                                                                                  "/*"),
                                                                                                  createScenario ("second",
                                                                                                                  "/*")),
                                                                                          parseSimple (),
                                                                                          null);

    assertThat (result.isSuccess ()).isTrue ();
    assertThat (result.value ()).hasSize (2);
    assertThat (result.detections ().getCount ()).isEqualTo (2);
  }

  @Test
  public void testAScenarioWithoutMatchAppliesUnconditionally ()
  {
    // the conditional scenario does not match the document, the unconditional one is a candidate
    // anyway
    final StepResult <ICommonsList <ScenarioMatch>> result = StepDetectScenarios.execute (detect (createScenario ("other",
                                                                                                                  "/no-such-element"),
                                                                                                  createScenario ("always",
                                                                                                                  null)),
                                                                                          parseSimple (),
                                                                                          null);

    assertThat (result.isSuccess ()).isTrue ();
    assertThat (result.value ()).hasSize (1);
    assertThat (result.value ().get (0).getScenarioID ()).isEqualTo ("always");
    assertThat (result.value ().get (0).getMatchExpression ()).isNull ();
    assertThat (result.detections ().getAll ().get (0).getText ().getDisplayTextLocaleIndependent ()).contains (
                                                                                                                "unconditionally");
  }

  @Test
  public void testDetectRequestedScenarioId ()
  {
    final StepResult <ICommonsList <ScenarioMatch>> result = StepDetectScenarios.execute (detect (createScenario ("simple",
                                                                                                                  "/no-such-element")),
                                                                                          parseSimple (),
                                                                                          "simple");

    assertThat (result.isSuccess ()).isTrue ();
    assertThat (result.value ()).hasSize (1);
    assertThat (result.value ().get (0).isUserSelected ()).isTrue ();
    assertThat (result.value ().get (0).getMatchExpression ()).isNull ();
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsExactly (StepDetectScenarios.CODE_SCENARIO_USER_SELECTED);
  }

  @Test
  public void testDetectUnknownRequestedIdFails ()
  {
    final StepResult <ICommonsList <ScenarioMatch>> result = StepDetectScenarios.execute (detect (createScenario ("simple",
                                                                                                                  "/*")),
                                                                                          parseSimple (),
                                                                                          "does-not-exist");

    assertThat (result.isSuccess ()).isFalse ();
    assertThat (result.value ()).isEmpty ();
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsExactly (StepDetectScenarios.CODE_SCENARIO_UNKNOWN_ID);
  }

  // --- step 4: SELECT_SCENARIO ---

  @Test
  public void testSelectSingleCandidate ()
  {
    final ScenarioMatch candidate = match ("simple");
    final StepResult <ICommonsList <ScenarioMatch>> result = StepSelectScenario.execute (List.of (candidate));

    assertThat (result.isSuccess ()).isTrue ();
    assertThat (result.value ().get (0)).isSameAs (candidate);
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsExactly (StepSelectScenario.CODE_SCENARIO_SELECTED);
  }

  @Test
  public void testSelectAmbiguousFails ()
  {
    final StepResult <ICommonsList <ScenarioMatch>> result = StepSelectScenario.execute (List.of (match ("first"),
                                                                                                  match ("second")));

    assertThat (result.isSuccess ()).isFalse ();
    assertThat (result.value ()).isEmpty ();
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsExactly (StepSelectScenario.CODE_SCENARIO_AMBIGUOUS);
    assertThat (result.detections ().getAll ().get (0).getText ().getDisplayTextLocaleIndependent ()).contains ("first")
                                                                                                     .contains ("second");
  }

  @Test
  public void testSelectRejectsEmptyInput ()
  {
    assertThrows (IllegalArgumentException.class, () -> StepSelectScenario.execute (List.of ()));
    assertThrows (NullPointerException.class, () -> StepSelectScenario.execute (null));
  }

  private static ScenarioMatch unconditional (final String name)
  {
    return new ScenarioMatch (createScenario (name, null), false, parseSimple ());
  }

  @Test
  public void testUnconditionalScenariosAreAppliedInAddition ()
  {
    final ScenarioMatch matched = match ("simple");
    final ScenarioMatch always = unconditional ("always");
    final StepResult <ICommonsList <ScenarioMatch>> result = StepSelectScenario.execute (List.of (always, matched));

    assertThat (result.isSuccess ()).isTrue ();
    // the matched scenario leads, whatever the candidate order was
    assertThat (result.value ().get (0)).isSameAs (matched);
    assertThat (result.value ()).containsExactly (matched, always);
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsExactly (StepSelectScenario.CODE_SCENARIO_SELECTED,
                                                                 StepSelectScenario.CODE_SCENARIO_SELECTED);
    assertThat (result.detections ().getAll ().get (1).getText ().getDisplayTextLocaleIndependent ()).contains (
                                                                                                                "in addition");
  }

  @Test
  public void testUnconditionalScenariosAloneAreSelected ()
  {
    final ScenarioMatch always = unconditional ("always");
    final StepResult <ICommonsList <ScenarioMatch>> result = StepSelectScenario.execute (List.of (always));

    assertThat (result.isSuccess ()).isTrue ();
    assertThat (result.value ().get (0)).isSameAs (always);
    assertThat (result.value ()).containsExactly (always);
  }

  @Test
  public void testUnconditionalScenariosDoNotMakeTheMatchAmbiguous ()
  {
    // two matched candidates are ambiguous; the unconditional ones are not part of that question
    final StepResult <ICommonsList <ScenarioMatch>> ambiguous = StepSelectScenario.execute (List.of (match ("first"),
                                                                                                     unconditional ("always"),
                                                                                                     match ("second")));
    assertThat (ambiguous.isSuccess ()).isFalse ();
    assertThat (ambiguous.value ()).isEmpty ();
    assertThat (ambiguous.detections ().getAll ().get (0).getText ().getDisplayTextLocaleIndependent ()).contains (
                                                                                                                   "first")
                                                                                                        .contains ("second")
                                                                                                        .doesNotContain ("always");

    final StepResult <ICommonsList <ScenarioMatch>> two = StepSelectScenario.execute (List.of (match ("simple"),
                                                                                               unconditional ("always"),
                                                                                               unconditional ("also")));
    assertThat (two.isSuccess ()).isTrue ();
    assertThat (two.value ()).hasSize (3);
  }
}
