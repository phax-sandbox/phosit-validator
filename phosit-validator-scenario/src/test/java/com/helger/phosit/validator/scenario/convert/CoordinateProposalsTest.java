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
package com.helger.phosit.validator.scenario.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.helger.diagnostics.error.level.EErrorLevel;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.phosit.validator.scenario.MockScenarios;
import com.helger.phosit.validator.scenario.ScenarioHelper;
import com.helger.phosit.validator.scenario.v3.ScenarioXmlType;
import com.helger.phosit.validator.scenario.v3.Scenarios;

/**
 * Test class for class {@link CoordinateProposals}.
 *
 * @author Andreas Schmitz
 */
public final class CoordinateProposalsTest
{
  private static Scenarios _read ()
  {
    return ScenarioConverter.toVersion3 (MockScenarios.readV2 ());
  }

  private static int _errorCount (final Scenarios aScenarios)
  {
    final ErrorList aErrors = new ErrorList ();
    ScenarioConverter.checkVersion3 (aScenarios, aErrors);
    return MockScenarios.messages (aErrors, EErrorLevel.ERROR).size ();
  }

  private static String _schemaID (final Scenarios aScenarios, final int nScenario)
  {
    final ScenarioXmlType aScenario = (ScenarioXmlType) aScenarios.getScenarioXmlOrScenarioPdf ().get (nScenario);
    return ScenarioHelper.getCoordinateID (aScenario.getValidateWithXmlSchema ().getResource ().get (0));
  }

  @Test
  public void testOnlyWhatHasNoCoordinateIsProposedFor ()
  {
    // Both scenarios validate with simple.xsd - that is one artifact, so it is proposed for once
    assertEquals (List.of ("the artifact 'simple.xsd' -> de.example:simple-xsd:1.0.0",
                           "the scenario 'SchemaOnly' -> de.example:schemaonly:1.0.0"),
                  CoordinateProposals.propose (_read (), "de.example", "1.0.0")
                                     .getAllMapped (CoordinateProposal::toString));
  }

  @Test
  public void testProposingChangesNothing ()
  {
    final Scenarios aScenarios = _read ();
    CoordinateProposals.propose (aScenarios, "de.example", "1.0.0");
    assertEquals (3, _errorCount (aScenarios));
    assertNull (ScenarioHelper.getCoordinateID (aScenarios.getScenarioXmlOrScenarioPdf ().get (1)));
    assertNull (_schemaID (aScenarios, 0));
  }

  @Test
  public void testAppliedProposalsMakeTheConfigurationConvertible ()
  {
    final Scenarios aScenarios = _read ();
    assertEquals (3, _errorCount (aScenarios));

    assertEquals (2, CoordinateProposals.apply (aScenarios, "de.example", "1.0.0").size ());
    // The shared artifact got one coordinate, and both scenarios point at it
    assertEquals (_schemaID (aScenarios, 0), _schemaID (aScenarios, 1));
    assertEquals (0, _errorCount (aScenarios));
    // What the configuration already stated stays as it was
    assertEquals ("org.kosit.validator.test:simple:1.0.0",
                  ScenarioHelper.getCoordinateID (aScenarios.getScenarioXmlOrScenarioPdf ().get (0)));
  }

  @Test
  public void testAppliedTwiceProposesNothingTheSecondTime ()
  {
    final Scenarios aScenarios = _read ();
    assertEquals (2, CoordinateProposals.apply (aScenarios, "de.example", "1.0.0").size ());
    assertTrue (CoordinateProposals.apply (aScenarios, "de.example", "1.0.0").isEmpty ());
  }

  @Test
  public void testAGroupIDThatIsNoCoordinatePartIsRejected ()
  {
    final Scenarios aScenarios = _read ();
    final var ex = assertThrows (IllegalArgumentException.class,
                                 () -> CoordinateProposals.propose (aScenarios, "de example", "1.0.0"));
    assertTrue (ex.getMessage ().contains ("is not a valid coordinate part"));
  }
}
