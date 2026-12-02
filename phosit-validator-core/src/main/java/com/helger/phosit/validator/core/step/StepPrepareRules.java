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

import java.net.URI;
import java.util.List;

import org.conformatron.api.model.action.CTStepResult;
import org.conformatron.api.model.detection.CTDetection;
import org.conformatron.api.model.detection.CTStandardSeverity;
import org.conformatron.api.model.rule.CTPreparedRuleSet;
import org.conformatron.api.model.validation.CTResolvedValidationArtifact;
import org.conformatron.api.model.validation.CTStandardValidationType;
import org.conformatron.api.model.validation.CTValidationArtifactReference;
import org.conformatron.api.model.validation.CTValidationType;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.concurrent.Immutable;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.phosit.validator.core.model.ArtifactReference;
import com.helger.phosit.validator.core.model.Detection;
import com.helger.phosit.validator.core.model.DetectionList;
import com.helger.phosit.validator.core.model.PreparedRuleSet;
import com.helger.phosit.validator.core.repo.ContentRepository;
import com.helger.phosit.validator.core.repo.ESchematronCompiler;
import com.helger.phosit.validator.core.xml.XMLSecurity;

/**
 * Step 6, prepare-rules: compiles the retrieved artifacts. The first failure cancels the run.
 *
 * @author Andreas Schmitz
 */
@Immutable
public final class StepPrepareRules
{
  public static final String CODE_RULE_COMPILED = "rule-compiled";
  public static final String CODE_RULE_PREPARE_ERROR = "rule-prepare-error";
  public static final String CODE_STEP_SKIPPED = "step-skipped";

  private static final Logger LOGGER = LoggerFactory.getLogger (StepPrepareRules.class);

  private StepPrepareRules ()
  {}

  public static @NonNull StepResult <ICommonsList <CTPreparedRuleSet>> execute (@NonNull final ContentRepository aRepository,
                                                                                @NonNull final List <CTResolvedValidationArtifact> aArtifacts,
                                                                                @NonNull final String sResourceID)
  {
    final ICommonsList <CTPreparedRuleSet> aRuleSets = new CommonsArrayList <> ();
    final ICommonsList <CTDetection> aDetections = new CommonsArrayList <> ();
    if (aArtifacts.isEmpty ())
    {
      aDetections.add (Detection.info (CODE_STEP_SKIPPED, sResourceID, "No artifacts retrieved (reason: no-artifacts)")
                                .build ());
      return new StepResult <> (CTStepResult.SKIPPED, aRuleSets, new DetectionList (aDetections));
    }
    for (final CTResolvedValidationArtifact aArtifact : aArtifacts)
    {
      final CTValidationArtifactReference aReference = aArtifact.getReference ();
      try
      {
        _prepare (aRepository, aArtifact, sResourceID, aRuleSets, aDetections);
      }
      catch (final RuntimeException ex)
      {
        LOGGER.error ("Could not prepare artifact " + aReference.getValidationArtifactReference (), ex);
        aDetections.add (StepRetrieveArtifacts.aboutArtifact (aReference,
                                                              CTStandardSeverity.ERROR,
                                                              CODE_RULE_PREPARE_ERROR,
                                                              sResourceID,
                                                              "Artifact could not be prepared: " + ex.getMessage ())
                                              .exception (ex)
                                              .build ());
        return new StepResult <> (CTStepResult.FAILURE, aRuleSets, new DetectionList (aDetections));
      }
    }
    return new StepResult <> (CTStepResult.SUCCESS, aRuleSets, new DetectionList (aDetections));
  }

  private static void _prepare (@NonNull final ContentRepository aRepository,
                                @NonNull final CTResolvedValidationArtifact aArtifact,
                                @NonNull final String sResourceID,
                                @NonNull final List <CTPreparedRuleSet> aRuleSets,
                                @NonNull final List <CTDetection> aDetections)
  {
    final CTValidationArtifactReference aReference = aArtifact.getReference ();
    final URI aURI = aReference.getValidationArtifactReference ();
    final String sDeclaredCompiler = aReference instanceof final ArtifactReference x ? x.compilerID () : null;
    final CTValidationType aType = aArtifact.getValidationType ();
    final String sEngineVersion = XMLSecurity.getProcessor ().getSaxonProductVersion ();
    if (aType == CTStandardValidationType.XSD)
    {
      aRuleSets.add (PreparedRuleSet.xsd (aReference, aRepository.createSchema (aURI)));
      aDetections.add (_compiled (aReference, sResourceID, "XML Schema"));
    }
    else
      if (aType == CTStandardValidationType.SCHEMATRON_SCHXSLT2_XSLT3)
      {
        final String sCompiler = sDeclaredCompiler != null ? sDeclaredCompiler : ESchematronCompiler.DEFAULT.getID ();
        aRuleSets.add (PreparedRuleSet.schematron (aReference,
                                                   aType,
                                                   aRepository.loadSchematronXslt (sCompiler, aURI),
                                                   sEngineVersion,
                                                   sCompiler));
        aDetections.add (_compiled (aReference, sResourceID, "Schematron via " + sCompiler));
      }
      else
        if (aType == CTStandardValidationType.SCHEMATRON_XSLT2)
        {
          // Transpiled ahead of time; the scenario may name the processor that did it
          aRuleSets.add (PreparedRuleSet.schematron (aReference,
                                                     aType,
                                                     aRepository.loadXsltScript (aURI),
                                                     sEngineVersion,
                                                     sDeclaredCompiler));
        }
        else
          throw new IllegalStateException ("Unsupported validation type " + aType.getID ());
  }

  private static @NonNull CTDetection _compiled (@NonNull final CTValidationArtifactReference aReference,
                                                 @NonNull final String sResourceID,
                                                 @Nullable final String sWhat)
  {
    return StepRetrieveArtifacts.aboutArtifact (aReference,
                                                CTStandardSeverity.NONE,
                                                CODE_RULE_COMPILED,
                                                sResourceID,
                                                "Compiled (" + sWhat + ")").build ();
  }
}
