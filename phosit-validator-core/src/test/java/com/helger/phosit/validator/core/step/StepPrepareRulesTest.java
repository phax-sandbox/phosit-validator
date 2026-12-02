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

import java.util.List;

import javax.xml.validation.Schema;

import org.conformatron.api.model.action.CTStepResult;
import org.conformatron.api.model.rule.CTPreparedRuleSet;
import org.conformatron.api.model.validation.CTResolvedValidationArtifact;
import org.conformatron.api.model.validation.CTStandardValidationType;
import org.conformatron.api.model.validation.CTValidationArtifactReference;
import org.junit.jupiter.api.Test;

import com.helger.collection.commons.ICommonsList;
import com.helger.phosit.validator.core.TestHelper;
import com.helger.phosit.validator.core.model.ArtifactReference;
import com.helger.phosit.validator.core.model.PreparedRuleSet;
import com.helger.phosit.validator.core.model.ResolvedArtifact;
import com.helger.phosit.validator.core.repo.ArtifactResolver;
import com.helger.phosit.validator.core.repo.ContentRepository;
import com.helger.phosit.validator.core.repo.ESchematronCompiler;
import com.helger.phosit.validator.testdata.TestResources;

import net.sf.saxon.s9api.XsltExecutable;

/**
 * Tests {@link StepPrepareRules} (step 6) on the artifacts produced by
 * {@link StepRetrieveArtifacts} (step 5).
 */
public class StepPrepareRulesTest
{

  private static final String DOCUMENT = "simple.xml";

  private final ContentRepository repository = TestHelper.createRepository ();

  private static List <CTResolvedValidationArtifact> retrieve (final String... references)
  {
    final StepResult <ICommonsList <CTResolvedValidationArtifact>> retrieved = StepRetrieveArtifacts.execute (new ArtifactResolver (TestResources.Simple.REPOSITORY_URI,
                                                                                                                                    true),
                                                                                                              List.of (references)
                                                                                                                  .stream ()
                                                                                                                  .map (ArtifactReference::of)
                                                                                                                  .toList (),
                                                                                                              DOCUMENT);
    assertThat (retrieved.isSuccess ()).isTrue ();
    return retrieved.value ();
  }

  @Test
  public void testCompilesSchematronAndSchema ()
  {
    final StepResult <ICommonsList <CTPreparedRuleSet>> result = StepPrepareRules.execute (this.repository,
                                                                                           retrieve ("simple.xsd",
                                                                                                     "simple.sch"),
                                                                                           DOCUMENT);

    assertThat (result.isSuccess ()).isTrue ();
    assertThat (result.value ()).hasSize (2);

    final var xsd = result.value ().get (0);
    assertThat (xsd.getEngineType ()).isEqualTo (CTStandardValidationType.XSD);
    assertThat (xsd.getCompiledArtifact ().getCompilation ()).isInstanceOf (Schema.class);
    assertThat (xsd.getOutputFormatName ()).isNull ();
    assertThat (xsd.getPhase ()).isNull ();

    final var schematron = result.value ().get (1);
    assertThat (schematron.getEngineType ()).isEqualTo (CTStandardValidationType.SCHEMATRON_SCHXSLT2_XSLT3);
    assertThat (schematron.getCompiledArtifact ().getCompilation ()).isInstanceOf (XsltExecutable.class);
    assertThat (schematron.getOutputFormatName ()).isEqualTo (PreparedRuleSet.OUTPUT_FORMAT_SVRL);
    assertThat (schematron.getPhase ()).isEqualTo (PreparedRuleSet.SCHEMATRON_PHASE_ALL);
    assertThat (schematron.getEngineVersion ()).isNotBlank ();
    assertThat (schematron.getArtifactReference ().getValidationArtifactReference ().toString ()).isEqualTo (
                                                                                                             "simple.sch");

    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsExactly (StepPrepareRules.CODE_RULE_COMPILED,
                                                                 StepPrepareRules.CODE_RULE_COMPILED);
  }

  private static List <CTResolvedValidationArtifact> retrieveDeclared (final CTValidationArtifactReference... references)
  {
    final StepResult <ICommonsList <CTResolvedValidationArtifact>> retrieved = StepRetrieveArtifacts.execute (new ArtifactResolver (TestResources.Simple.REPOSITORY_URI,
                                                                                                                                    true),
                                                                                                              List.of (references),
                                                                                                              DOCUMENT);
    assertThat (retrieved.isSuccess ()).isTrue ();
    return retrieved.value ();
  }

  private static PreparedRuleSet single (final StepResult <ICommonsList <CTPreparedRuleSet>> result)
  {
    assertThat (result.isSuccess ()).isTrue ();
    assertThat (result.value ()).hasSize (1);
    return (PreparedRuleSet) result.value ().get (0);
  }

  @Test
  public void testAheadOfTimeTranspiledXsltIsPassThrough ()
  {
    final StepResult <ICommonsList <CTPreparedRuleSet>> result = StepPrepareRules.execute (this.repository,
                                                                                           retrieve ("simple.xsl"),
                                                                                           DOCUMENT);

    assertThat (result.isSuccess ()).isTrue ();
    assertThat (result.value ()).hasSize (1);
    // an artifact that needed no preparation is not worth a report entry
    assertThat (result.detections ().getAll ()).isEmpty ();
    // and without a declaration nothing is claimed about the processor that produced it
    assertThat (single (result).getTranspilerID ()).isNull ();
  }

  @Test
  public void testTheDeclaredProcessorOfAPrecompiledXsltIsRecorded ()
  {
    final StepResult <ICommonsList <CTPreparedRuleSet>> result = StepPrepareRules.execute (this.repository,
                                                                                           retrieveDeclared (ArtifactReference.of ("simple.xsl",
                                                                                                                                   "schxslt")),
                                                                                           DOCUMENT);

    // still nothing to prepare, but the report can now state how the rule set was built
    assertThat (result.detections ().getAll ()).isEmpty ();
    assertThat (single (result).getTranspilerID ()).isEqualTo ("schxslt");
  }

  @Test
  public void testTheDeclaredProcessorCompilesTheSchematron ()
  {
    // the action defaults to schxslt; the scenario names another processor for this rule set
    final StepResult <ICommonsList <CTPreparedRuleSet>> result = StepPrepareRules.execute (this.repository,
                                                                                           retrieveDeclared (ArtifactReference.of ("simple.sch",
                                                                                                                                   ESchematronCompiler.ISO_SCHEMATRON.getID ())),
                                                                                           DOCUMENT);

    assertThat (single (result).getTranspilerID ()).isEqualTo (ESchematronCompiler.ISO_SCHEMATRON.getID ());
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsExactly (StepPrepareRules.CODE_RULE_COMPILED);
  }

  @Test
  public void testBrokenSchematronFailsTheStep ()
  {
    final CTResolvedValidationArtifact broken = new ResolvedArtifact (ArtifactReference.of ("does-not-compile.sch"),
                                                                      CTStandardValidationType.SCHEMATRON_SCHXSLT2_XSLT3,
                                                                      "not a schematron".getBytes ());

    final StepResult <ICommonsList <CTPreparedRuleSet>> result = StepPrepareRules.execute (this.repository,
                                                                                           List.of (broken),
                                                                                           DOCUMENT);

    assertThat (result.isSuccess ()).isFalse ();
    assertThat (result.status ()).isEqualTo (CTStepResult.FAILURE);
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsExactly (StepPrepareRules.CODE_RULE_PREPARE_ERROR);
    assertThat (result.detections ().getWorstSeverity ().isError ()).isTrue ();
  }

  @Test
  public void testNoArtifactsSkipsTheStep ()
  {
    final StepResult <ICommonsList <CTPreparedRuleSet>> result = StepPrepareRules.execute (this.repository,
                                                                                           List.of (),
                                                                                           DOCUMENT);

    assertThat (result.status ()).isEqualTo (CTStepResult.SKIPPED);
    assertThat (result.value ()).isEmpty ();
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsExactly (StepPrepareRules.CODE_STEP_SKIPPED);
  }
}
