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

import org.conformatron.api.model.conformance.CTDecision;
import org.junit.jupiter.api.Test;

import com.helger.phosit.validator.core.config.ScenarioSet;
import com.helger.phosit.validator.core.report.CVRAssert;
import com.helger.phosit.validator.testdata.TestResources;

/**
 * A configuration with a scenario matched by expression and a scenario without match: the second
 * one applies unconditionally, in addition to the first - one run, two conformance targets, one
 * decision over both.
 */
public class UnconditionalScenarioTest
{

  private static ValidationResult validate (final URI document)
  {
    final ScenarioSet configuration = TestHelper.load (TestResources.Simple.SCENARIOS_WITH_UNCONDITIONAL);
    // the shared test repository lives inside an archive, so this engine is allowed to resolve into
    // one
    return new ConformanceValidator (configuration.scenarios (), true).validate (TestHelper.read (document));
  }

  @Test
  public void testBothScenariosAreApplied () throws Exception
  {
    final ValidationResult result = validate (TestResources.Simple.SIMPLE_VALID);

    assertThat (result.isCompleted ()).isTrue ();
    assertThat (result.getSelectedScenarioName ()).isEqualTo ("Simple");
    assertThat (result.getAppliedScenarioNames ()).containsExactly ("Simple", "Always");
    // the rule sets of both scenarios ran: schema and schematron of "Simple", the schematron of
    // "Always"
    assertThat (result.getFindingsByRuleSet ()).hasSize (3);
    assertThat (result.isConformant ()).isTrue ();
    assertThat (result.getDecision ()).isEqualTo (CTDecision.ACCEPT);
    // and the report is a CVR
    final ByteArrayOutputStream out = new ByteArrayOutputStream ();
    result.writeCVR (out);
    CVRAssert.assertValidCvr ("unconditional-both", out.toByteArray ());
  }

  @Test
  public void testAFindingInEitherScenarioRejects ()
  {
    final ValidationResult result = validate (TestResources.Simple.SCHEMATRON_INVALID);

    assertThat (result.isCompleted ()).isTrue ();
    assertThat (result.getAppliedScenarioNames ()).containsExactly ("Simple", "Always");
    assertThat (result.isConformant ()).isFalse ();
    assertThat (result.getDecision ()).isEqualTo (CTDecision.REJECT);
  }
}
