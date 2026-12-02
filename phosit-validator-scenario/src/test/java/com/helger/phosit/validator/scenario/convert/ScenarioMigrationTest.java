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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.helger.phosit.validator.scenario.MockScenarios;
import com.helger.phosit.validator.scenario.v2.Scenario2Marshaller;
import com.helger.phosit.validator.scenario.v3.Scenario3Marshaller;

/**
 * Test class for class {@link ScenarioMigration}.
 *
 * @author Andreas Schmitz
 */
public final class ScenarioMigrationTest
{
  private static Path _resource (final String sName) throws URISyntaxException
  {
    return Path.of (ScenarioMigrationTest.class.getResource ("/" + sName).toURI ());
  }

  @Test
  public void testMissingCoordinatesAreProposedAndNothingIsConverted () throws Exception
  {
    final MigrationResult aResult = ScenarioMigration.toVersion3 (_resource (MockScenarios.V2_SAMPLE), null, "1.0.0", false);

    assertEquals (EMigrationOutcome.COORDINATES_PROPOSED, aResult.outcome ());
    assertFalse (aResult.isConverted ());
    assertNull (aResult.converted ());
    assertEquals (List.of ("the artifact 'simple.xsd' -> " + ScenarioMigration.PLACEHOLDER_GROUP_ID + ":simple-xsd:1.0.0",
                           "the scenario 'SchemaOnly' -> " + ScenarioMigration.PLACEHOLDER_GROUP_ID + ":schemaonly:1.0.0"),
                  aResult.proposals ().stream ().map (CoordinateProposal::toString).toList ());
  }

  @Test
  public void testAGroupIDAloneDoesNotAcceptTheProposals () throws Exception
  {
    final MigrationResult aResult = ScenarioMigration.toVersion3 (_resource (MockScenarios.V2_SAMPLE),
                                                                  "de.example",
                                                                  "1.0.0",
                                                                  false);
    assertEquals (EMigrationOutcome.COORDINATES_PROPOSED, aResult.outcome ());
    assertEquals (2, aResult.proposals ().size ());
  }

  @Test
  public void testAcceptedProposalsAreWrittenIn () throws Exception
  {
    final MigrationResult aResult = ScenarioMigration.toVersion3 (_resource (MockScenarios.V2_SAMPLE),
                                                                  "de.example",
                                                                  "1.0.0",
                                                                  true);
    assertEquals (EMigrationOutcome.CONVERTED, aResult.outcome ());
    assertEquals (2, aResult.proposals ().size ());
    assertEquals (Scenario2Marshaller.NAMESPACE_URI, aResult.rootNamespace ());

    final String sXML = new Scenario3Marshaller ().getAsString (aResult.converted ());
    assertEquals (2, new Scenario3Marshaller ().read (sXML).getScenarioXmlOrScenarioPdf ().size ());
    assertTrue (sXML.contains ("<artifactId>schemaonly</artifactId>"));
    assertTrue (sXML.contains ("<groupId>de.example</groupId>"));
  }

  @Test
  public void testAConfigurationOfVersion3IsLeftAlone () throws Exception
  {
    final MigrationResult aResult = ScenarioMigration.toVersion3 (_resource (MockScenarios.V3_PLAYGROUND),
                                                                  "de.example",
                                                                  "1.0.0",
                                                                  true);
    assertEquals (EMigrationOutcome.ALREADY_VERSION_3, aResult.outcome ());
    assertEquals (Scenario3Marshaller.NAMESPACE_URI, aResult.rootNamespace ());
    assertNull (aResult.converted ());
  }

  @Test
  public void testAnotherDocumentIsNoScenarioConfiguration (@TempDir final Path aDir) throws Exception
  {
    final Path aOther = Files.writeString (aDir.resolve ("other.xml"),
                                           "<other xmlns=\"urn:example\"/>",
                                           StandardCharsets.UTF_8);
    final MigrationResult aResult = ScenarioMigration.toVersion3 (aOther, "de.example", "1.0.0", true);
    assertEquals (EMigrationOutcome.NO_SCENARIO_CONFIGURATION, aResult.outcome ());
    assertEquals ("urn:example", aResult.rootNamespace ());
  }

  @Test
  public void testAFileThatIsNoXmlIsNoScenarioConfiguration (@TempDir final Path aDir) throws Exception
  {
    final Path aText = Files.writeString (aDir.resolve ("notes.txt"), "this is no XML", StandardCharsets.UTF_8);
    final MigrationResult aResult = ScenarioMigration.toVersion3 (aText, "de.example", "1.0.0", true);
    assertEquals (EMigrationOutcome.NO_SCENARIO_CONFIGURATION, aResult.outcome ());
    assertNull (aResult.rootNamespace ());
  }

  @Test
  public void testAMissingFileCanNotBeRead (@TempDir final Path aDir)
  {
    assertThrows (NoSuchFileException.class,
                  () -> ScenarioMigration.toVersion3 (aDir.resolve ("none.xml"), "de.example", "1.0.0", true));
  }
}
