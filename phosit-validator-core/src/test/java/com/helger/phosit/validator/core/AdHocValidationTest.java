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
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.util.List;

import org.conformatron.api.model.action.CTActionType;
import org.conformatron.api.model.conformance.CTDecision;
import org.conformatron.api.model.detection.CTDetection;
import org.junit.jupiter.api.Test;

import com.helger.phosit.validator.core.config.Scenario;
import com.helger.phosit.validator.core.repo.UriHelper;
import com.helger.phosit.validator.core.report.CVRAssert;
import com.helger.phosit.validator.core.step.StepApplyRules;
import com.helger.phosit.validator.core.step.StepParseDocument;
import com.helger.phosit.validator.core.step.StepRetrieveArtifacts;
import com.helger.phosit.validator.testdata.TestResources;

/**
 * The ad hoc validation — "run this Schematron against this document" — as a scenario assembled at
 * runtime ({@link Scenario#adHoc}) and run by the one engine: no scenarios.xml, no match, the
 * directory of the Schematron as repository, and a CVR like every other run.
 */
public class AdHocValidationTest
{

  private static URI schematron (final String name)
  {
    return UriHelper.resolve (TestResources.Simple.REPOSITORY_URI, name, true);
  }

  private static ValidationResult validate (final URI document, final String schematron)
  {
    return ConformanceValidator.adHoc (schematron (schematron), true).validate (TestHelper.read (document));
  }

  private static List <String> codes (final ValidationResult result)
  {
    return result.getAllDetections ().stream ().map (CTDetection::getCode).toList ();
  }

  @Test
  public void testTheScenarioAppliesUnconditionallyWithTheRuleSetAlone ()
  {
    final Scenario scenario = Scenario.adHoc (List.of (schematron ("simple.sch")), null, true);

    assertThat (scenario.isUnconditional ()).isTrue ();
    assertThat (scenario.getName ()).isEqualTo ("simple.sch");
    assertThat (scenario.getDeclaration ().getValidateWithXmlSchema ()).isNull ();
    assertThat (scenario.getDeclaration ().getValidateWithSchematron ()).hasSize (1);
    assertThat (scenario.getDeclaration ().getValidateWithSchematron ().get (0).getResource ().getLocation ())
                                                                                                              .isEqualTo ("simple.sch");
    // the directory of the schematron is the repository
    assertThat (scenario.getRepository ().getRepository ().toString ()).endsWith ("/repository/");
    assertThat (scenario.getDefinitionFile ()).isNull ();
  }

  @Test
  public void testConformantDocument () throws Exception
  {
    final ValidationResult result = validate (TestResources.Simple.SIMPLE_VALID, "simple.sch");

    assertThat (result.isCompleted ()).isTrue ();
    assertThat (result.isConformant ()).isTrue ();
    assertThat (result.getDecision ()).isEqualTo (CTDecision.ACCEPT);
    assertThat (result.getSelectedScenarioName ()).isEqualTo ("simple.sch");
    // the report of an ad hoc run is a CVR like any other
    final ByteArrayOutputStream out = new ByteArrayOutputStream ();
    result.writeCVR (out);
    CVRAssert.assertValidCvr ("adhoc-conformant", out.toByteArray ());
  }

  @Test
  public void testDocumentWithFindings ()
  {
    final ValidationResult result = validate (TestResources.Simple.SCHEMATRON_INVALID, "simple.sch");

    assertThat (result.isCompleted ()).isTrue ();
    assertThat (result.isConformant ()).isFalse ();
    assertThat (result.getDecision ()).isEqualTo (CTDecision.REJECT);
    // per step-07 spec the assert id becomes the detection code
    assertThat (codes (result)).contains ("content-1");
  }

  @Test
  public void testProcessingErrorCancelsTheRun ()
  {
    final ValidationResult result = validate (TestResources.Simple.SIMPLE_VALID, "simple-runtime-error.sch");

    assertThat (result.isCompleted ()).isFalse ();
    assertThat (result.getCancelledAt ()).isEqualTo (CTActionType.APPLY_RULES);
    assertThat (result.getDecision ()).isEqualTo (CTDecision.REJECT);
    assertThat (codes (result)).contains (StepApplyRules.CODE_RULE_ENGINE_ERROR);
  }

  @Test
  public void testASchematronWithoutRepositoryIsAConfigurationError ()
  {
    // no repository can be derived from these two: an archive without the permission to reach into
    // it, and a
    // relative URI - that is a mistake of whoever assembles the engine, not a property of any
    // document
    assertThrows (IllegalArgumentException.class,
                  () -> Scenario.adHoc (List.of (UriHelper.resolve (TestResources.getJarRepository (),
                                                                    "simple.sch",
                                                                    true)), null, false));
    assertThrows (IllegalArgumentException.class,
                  () -> Scenario.adHoc (List.of (URI.create ("simple.sch")), null, false));
  }

  @Test
  public void testASetOfArtifactsIsOneScenario ()
  {
    // schema and rules together, the repository derived as their common parent directory
    final Scenario scenario = Scenario.adHoc (List.of (schematron ("simple.xsd"), schematron ("simple.sch")),
                                              null,
                                              true);

    assertThat (scenario.isUnconditional ()).isTrue ();
    assertThat (scenario.getName ()).isEqualTo ("simple.xsd, simple.sch");
    assertThat (scenario.getDeclaration ().getValidateWithXmlSchema ().getResource ()).extracting ("location")
                                                                                      .containsExactly ("simple.xsd");
    assertThat (scenario.getDeclaration ().getValidateWithSchematron ()).hasSize (1);
    assertThat (scenario.getRepository ().getRepository ().toString ()).endsWith ("/repository/");
  }

  @Test
  public void testTheSetAppliesSchemaAndRules ()
  {
    final ConformanceValidator engine = ConformanceValidator.adHoc (List.of (schematron ("simple.xsd"),
                                                                             schematron ("simple.sch")),
                                                                    TestResources.Simple.REPOSITORY_URI,
                                                                    true);

    final ValidationResult valid = engine.validate (TestHelper.read (TestResources.Simple.SIMPLE_VALID));
    assertThat (valid.getFindingsByRuleSet ()).hasSize (2);
    assertThat (valid.getDecision ()).isEqualTo (CTDecision.ACCEPT);

    // the schema rejects what the rules alone would not see
    final ValidationResult invalid = engine.validate (TestHelper.read (TestResources.Simple.SCHEMA_INVALID));
    assertThat (invalid.getDecision ()).isEqualTo (CTDecision.REJECT);
    assertThat (codes (invalid)).contains (StepApplyRules.CODE_SCHEMA_VIOLATION);
  }

  @Test
  public void testArtifactsMustLieWithinTheRepository ()
  {
    // the repository is the input directory, the artifact lives in the repository directory next to
    // it
    final URI elsewhere = UriHelper.resolve (TestResources.Simple.REPOSITORY_URI, "../input/", true);
    assertThrows (IllegalArgumentException.class,
                  () -> Scenario.adHoc (List.of (schematron ("simple.sch")), elsewhere, true));
  }

  @Test
  public void testAnArtifactOfUnknownKindIsRejected ()
  {
    assertThrows (IllegalArgumentException.class, () -> Scenario.adHoc (List.of (schematron ("some.txt")), null, true));
    assertThrows (IllegalArgumentException.class, () -> Scenario.adHoc (List.of (), null, true));
  }

  @Test
  public void testMissingSchematronCancelsInTheRetrieveStep ()
  {
    final ValidationResult result = validate (TestResources.Simple.SIMPLE_VALID, "does-not-exist.sch");

    assertThat (result.getCancelledAt ()).isEqualTo (CTActionType.RETRIEVE_ARTIFACTS);
    // reported under the canonical step-5 code, not a generic ad hoc preparation error
    assertThat (codes (result)).contains (StepRetrieveArtifacts.CODE_ARTIFACT_MISSING);
  }

  @Test
  public void testNotWellformedDocumentCancelsBeforeRules ()
  {
    final ValidationResult result = validate (TestResources.Simple.NOT_WELLFORMED, "simple.sch");

    assertThat (result.getCancelledAt ()).isEqualTo (CTActionType.PARSE_DOCUMENT);
    assertThat (codes (result)).contains (StepParseDocument.CODE_NOT_WELLFORMED);
  }
}
