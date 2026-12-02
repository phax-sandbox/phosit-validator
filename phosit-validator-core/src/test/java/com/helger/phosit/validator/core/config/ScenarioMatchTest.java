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
package com.helger.phosit.validator.core.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import com.helger.phosit.validator.core.TestHelper;
import com.helger.phosit.validator.core.model.ParsedXmlSource;
import com.helger.phosit.validator.core.step.StepParseDocument;
import com.helger.phosit.validator.core.step.StepResult;
import com.helger.phosit.validator.testdata.TestResources;

/**
 * Tests the {@link ScenarioMatch} handshake object over a {@link Scenario}.
 */
public class ScenarioMatchTest
{

  private static StepResult <ParsedXmlSource> parseSimple ()
  {
    return StepParseDocument.execute (TestHelper.read (TestResources.Simple.SIMPLE_VALID));
  }

  private static Scenario createNamedScenario ()
  {
    return TestHelper.createScenario ("simple", "/simple");
  }

  @Test
  public void testWrapsTheScenario ()
  {
    final StepResult <ParsedXmlSource> parsed = parseSimple ();
    final Scenario scenario = createNamedScenario ();
    final ScenarioMatch match = new ScenarioMatch (scenario, false, parsed.value ());

    assertThat (match.getScenario ()).isSameAs (scenario);
    assertThat (match.getScenarioID ()).isEqualTo ("simple");
    assertThat (match.getScenarioName ()).isEqualTo ("simple");
    assertThat (match.getMatchExpression ()).isEqualTo ("/simple");
    assertThat (match.isUserSelected ()).isFalse ();
    // the XPath match does not expose the matched value
    assertThat (match.getMatchedValue ()).isNull ();
    assertThat (match.getArtifactReferences ()).isNotEmpty ();
    assertThat (match.getParsedSource ()).isSameAs (parsed.value ());
    // assembled in code, read from no file
    assertThat (match.getScenario ().getDefinitionFile ()).isNull ();
  }

  @Test
  public void testAUserSelectedScenarioHasNoMatchExpression ()
  {
    final ScenarioMatch match = new ScenarioMatch (createNamedScenario (), true, parseSimple ().value ());

    assertThat (match.isUserSelected ()).isTrue ();
    assertThat (match.getMatchExpression ()).isNull ();
  }

  @Test
  public void testRejectsNullArguments ()
  {
    final StepResult <ParsedXmlSource> parsed = parseSimple ();
    assertThrows (NullPointerException.class, () -> new ScenarioMatch (null, false, parsed.value ()));
    assertThrows (NullPointerException.class, () -> new ScenarioMatch (createNamedScenario (), false, null));
  }
}
