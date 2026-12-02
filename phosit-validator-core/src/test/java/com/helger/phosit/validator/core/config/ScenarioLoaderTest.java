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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.nio.charset.StandardCharsets;

import org.conformatron.api.model.detection.CTStandardSeverity;
import org.junit.jupiter.api.Test;

import com.helger.diver.api.coord.DVRCoordinate;
import com.helger.phosit.validator.core.TestHelper;
import com.helger.phosit.validator.scenario.ScenarioHelper;
import com.helger.phosit.validator.scenario.v3.ResourceType;
import com.helger.phosit.validator.testdata.TestData;
import com.helger.phosit.validator.testdata.TestResources;

/**
 * Tests {@link ScenarioLoader}.
 *
 * @author Andreas Penski
 */
public final class ScenarioLoaderTest
{
  private static ScenarioSet _load (final URI aScenarios)
  {
    return TestHelper.load (aScenarios);
  }

  private static ResourceType _firstSchema (final Scenario aScenario)
  {
    return aScenario.getDeclaration ().getValidateWithXmlSchema ().getResource ().get (0);
  }

  @Test
  public void testAScenarioWrittenFor20Loads ()
  {
    final ScenarioSet aSet = _load (TestResources.Simple.SCENARIOS_WRITTEN_FOR_2_0);
    final Scenario aSimple = aSet.scenarios ().get (0);

    // an empty acceptMatch is a placeholder, not an XPath - loading did not choke on it
    assertThat (aSimple.getDeclaration ().getAcceptMatch ()).isNullOrEmpty ();
    assertThat (aSimple.isUnconditional ()).isFalse ();
    assertThat (aSimple.getDefinitionFile ()).isEqualTo (TestResources.Simple.SCENARIOS_WRITTEN_FOR_2_0.toString ());
    assertThat (aSet.definitionFile ()).isEqualTo (TestResources.Simple.SCENARIOS_WRITTEN_FOR_2_0.toString ());
    // the processor is named at the rule set, the overrides are declared with it
    assertThat (aSimple.getDeclaration ().getValidateWithSchematron ().get (0).getCompiler ()).isEqualTo ("schxslt");
    // the ids of the scenario and of its artifacts are read
    assertThat (aSimple.getDeclaredID ()).isEqualTo ("org.kosit.validator.test:simple:1.0.0");
    assertThat (ScenarioHelper.getCoordinateID (_firstSchema (aSimple))).isEqualTo ("org.kosit.validator.test:simple-xsd:1.0.0");
    assertThat (ScenarioHelper.getCoordinateID (aSimple.getDeclaration ()
                                                       .getValidateWithSchematron ()
                                                       .get (0)
                                                       .getResource ())).isEqualTo ("org.kosit.validator.test:simple-rules:1.0.0:compiled");
    assertThat (aSimple.getSeverityOverrides ().get ("rejected")).isEqualTo (CTStandardSeverity.WARNING);
  }

  @Test
  public void testAScenarioWrittenInVersion3LoadsIntoTheSameModel ()
  {
    final Scenario aV2 = _load (TestResources.Simple.SCENARIOS_WRITTEN_FOR_2_0).scenarios ().get (0);
    final Scenario aV3 = _load (TestResources.Simple.SCENARIOS_V3).scenarios ().get (0);

    assertThat (aV3.getName ()).isEqualTo (aV2.getName ());
    assertThat (aV3.getDeclaration ().getMatch ()).isEqualTo (aV2.getDeclaration ().getMatch ());
    assertThat (aV3.getSeverityOverrides ()).isEqualTo (aV2.getSeverityOverrides ());
    assertThat (aV3.getDeclaredID ()).isEqualTo ("org.kosit.validator.test:simple:1.0.0");
    assertThat (aV3.isUnconditional ()).isFalse ();

    // the report embeds what the configuration wrote, so the two differ exactly there
    assertThat (new String (aV3.getDeclarationXML (), StandardCharsets.UTF_8)).contains (
                                                                                         "urn:kosit:validator:scenario:3")
                                                                              .contains (":type=\"ScenarioXmlType\"")
                                                                              .contains ("artifactId>simple<");
    assertThat (new String (aV2.getDeclarationXML (), StandardCharsets.UTF_8)).contains ("framework/2/scenarios")
                                                                              .contains ("org.kosit.validator.test:simple:1.0.0");
  }

  @Test
  public void testEveryResourceIsResolvedInTheRepositoryItNames ()
  {
    final Scenario aScenario = _load (TestResources.Simple.SCENARIOS_V3_REPOSITORIES).scenarios ().get (0);

    assertThat (aScenario.getRepository ("standard").getRepository ().toString ()).endsWith ("/standard/");
    assertThat (aScenario.getRepository ("national").getRepository ().toString ()).endsWith ("/national/");
    assertThatThrownBy ( () -> aScenario.getRepository ("nowhere")).isInstanceOf (IllegalStateException.class)
                                                                   .hasMessageContaining ("does not declare");
  }

  @Test
  public void testAPdfScenarioIsRefusedWhileLoading ()
  {
    assertThatThrownBy ( () -> _load (TestResources.Simple.SCENARIOS_V3_PDF)).isInstanceOf (IllegalStateException.class)
                                                                             .hasMessageContaining ("Simple as PDF")
                                                                             .hasMessageContaining ("validates a PDF document");
  }

  @Test
  public void testAPseudoVersionIsRefusedWhileLoading ()
  {
    assertThatThrownBy ( () -> _load (TestResources.Simple.SCENARIOS_V3_PSEUDO_VERSION)).isInstanceOf (IllegalStateException.class)
                                                                                        .hasMessageContaining ("org.kosit.validator.test:simple-xsd:latest")
                                                                                        .hasMessageContaining ("pseudo version 'latest'");
  }

  @Test
  public void testAConcreteVersionThatIsNoDvrVersionIsKeptAsWritten ()
  {
    // 1.09.2 has a leading zero and so no DVR form, but it is a concrete version and identifies the
    // artifact
    final Scenario aScenario = _load (TestResources.Simple.SCENARIOS_V3_NOT_DVR).scenarios ().get (0);

    final String sID = ScenarioHelper.getCoordinateID (_firstSchema (aScenario));
    assertThat (sID).isEqualTo ("org.kosit.validator.test:simple-xsd:1.09.2");
    assertThatThrownBy ( () -> DVRCoordinate.parseOrThrow (sID)).isInstanceOf (Exception.class);
  }

  @Test
  public void testAValidFromDateIsRefusedWhileLoading ()
  {
    assertThatThrownBy ( () -> _load (TestResources.Simple.SCENARIOS_V3_VALID_FROM)).isInstanceOf (IllegalStateException.class)
                                                                                    .hasMessageContaining ("is valid from 2027-01-01");
  }

  @Test
  public void testOneCoordinateForTwoArtifactsIsRefused ()
  {
    assertThatThrownBy ( () -> _load (TestResources.Simple.SCENARIOS_V3_ARTIFACT_CONFLICT)).isInstanceOf (IllegalStateException.class)
                                                                                           .hasMessageContaining ("'org.kosit.validator.test:simple-xsd:1.0.0' is declared for both 'simple.xsd' and 'simple.xsl'");
  }

  @Test
  public void testOneCoordinateForTwoScenariosIsRefused ()
  {
    assertThatThrownBy ( () -> _load (TestResources.Simple.SCENARIOS_V3_SCENARIO_CONFLICT)).isInstanceOf (IllegalStateException.class)
                                                                                           .hasMessageContaining ("'Simple' and 'Simple again' both declare the coordinate 'org.kosit.validator.test:simple:1.0.0'");
  }

  @Test
  public void testOneArtifactSharedByTwoScenariosLoads ()
  {
    final ScenarioSet aSet = _load (TestResources.Simple.SCENARIOS_V3_SHARED_ARTIFACT);

    assertThat (aSet.scenarios ()).hasSize (2);
    assertThat (ScenarioHelper.getCoordinateID (_firstSchema (aSet.scenarios ().get (1)))).isEqualTo (ScenarioHelper
                                                                                                                    .getCoordinateID (_firstSchema (aSet.scenarios ()
                                                                                                                                                        .get (0))));
  }

  @Test
  public void testAFrameworkIncrementLoads ()
  {
    assertThat (_load (TestData.file ("examples/versioning/scenarios-base.xml")).scenarios ()).isNotEmpty ();
    assertThat (_load (TestData.file ("examples/versioning/scenarios-increment.xml")).scenarios ()).isNotEmpty ();
  }

  @Test
  public void testUnusableFilesAreRefused ()
  {
    for (final URI aURI : new URI [] { TestData.file ("examples/versioning/scenarios-newfeature.xml"),
                                       TestData.file ("examples/versioning/scenarios-newversion.xml"),
                                       TestResources.Invalid.SCENARIOS,
                                       TestResources.Invalid.SCENARIOS_ILLFORMED,
                                       TestResources.Simple.NOT_EXISTING })
      assertThatThrownBy ( () -> _load (aURI)).isInstanceOf (IllegalStateException.class);
    assertThatThrownBy ( () -> _load (TestResources.Simple.SIMPLE_VALID)).isInstanceOf (IllegalStateException.class)
                                                                         .hasMessageContaining ("is not supported");
  }
}
