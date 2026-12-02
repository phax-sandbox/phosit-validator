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

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Locale;

import org.conformatron.api.model.action.CTStepResult;
import org.conformatron.api.model.detection.CTDetection;
import org.conformatron.api.model.detection.CTSeverity;
import org.conformatron.api.model.detection.CTStandardSeverity;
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
import com.helger.phosit.validator.core.model.DetectionLocation;
import com.helger.phosit.validator.core.model.ReadResource;
import com.helger.phosit.validator.core.model.ResolvedArtifact;
import com.helger.phosit.validator.core.repo.ArtifactResolver;

/**
 * Step 5, retrieve-artifacts: resolves and loads all artifacts, confined to the repository. All
 * references are tried, so the report lists every problem; a single one fails the step.
 *
 * @author Andreas Schmitz
 */
@Immutable
public final class StepRetrieveArtifacts
{
  public static final String CODE_ARTIFACTS_RETRIEVED = "artifacts-retrieved";
  public static final String CODE_ARTIFACT_MISSING = "artifact-missing";
  public static final String CODE_ARTIFACT_CORRUPT = "artifact-corrupt";
  public static final String CODE_ARTIFACT_ACCESS_DENIED = "artifact-access-denied";

  private static final Logger LOGGER = LoggerFactory.getLogger (StepRetrieveArtifacts.class);

  private StepRetrieveArtifacts ()
  {}

  /**
   * @return The validation type derived from the extension of the reference.
   * @throws IllegalArgumentException
   *         for an unknown extension
   */
  public static @NonNull CTValidationType determineValidationType (@NonNull final CTValidationArtifactReference aReference)
  {
    final String sPath = aReference.getValidationArtifactReference ().toString ().toLowerCase (Locale.ROOT);
    if (sPath.endsWith (".xsd"))
      return CTStandardValidationType.XSD;
    if (sPath.endsWith (".sch"))
      return CTStandardValidationType.SCHEMATRON_SCHXSLT2_XSLT3;
    if (sPath.endsWith (".xsl") || sPath.endsWith (".xslt"))
      return CTStandardValidationType.SCHEMATRON_XSLT2;
    throw new IllegalArgumentException ("Can not determine validation type from reference '" + sPath + "'");
  }

  static Detection.@NonNull Builder aboutArtifact (@NonNull final CTValidationArtifactReference aReference,
                                                   @NonNull final CTSeverity aSeverity,
                                                   @NonNull final String sCode,
                                                   @NonNull final String sResourceID,
                                                   @Nullable final String sText)
  {
    final DetectionLocation aLocation = new DetectionLocation (sResourceID,
                                                               0,
                                                               0,
                                                               null,
                                                               aReference.getValidationArtifactReference ()
                                                                         .toString ());
    return Detection.builder (aSeverity, sCode, aLocation, sText)
                    .attribute (Detection.ATTR_ARTIFACT_ID, ArtifactReference.getReportedID (aReference));
  }

  public static @NonNull StepResult <ICommonsList <CTResolvedValidationArtifact>> execute (@NonNull final ArtifactResolver aResolver,
                                                                                           @NonNull final List <? extends CTValidationArtifactReference> aReferences,
                                                                                           @NonNull final String sResourceID)
  {
    final ICommonsList <CTResolvedValidationArtifact> aArtifacts = new CommonsArrayList <> ();
    final ICommonsList <CTDetection> aDetections = new CommonsArrayList <> ();
    for (final CTValidationArtifactReference aReference : aReferences)
      aDetections.add (_retrieve (aResolver, aReference, sResourceID, aArtifacts));
    return new StepResult <> (aArtifacts.size () == aReferences.size () ? CTStepResult.SUCCESS : CTStepResult.FAILURE,
                              aArtifacts,
                              new DetectionList (aDetections));
  }

  private static @NonNull CTDetection _retrieve (@NonNull final ArtifactResolver aResolver,
                                                 @NonNull final CTValidationArtifactReference aReference,
                                                 @NonNull final String sResourceID,
                                                 @NonNull final List <CTResolvedValidationArtifact> aArtifacts)
  {
    final CTSeverity aError = CTStandardSeverity.ERROR;
    try
    {
      // Security first: an escaping reference is rejected before it is interpreted or read
      final URI aResolved = aResolver.resolve (aReference.getValidationArtifactReference ());
      final CTValidationType aType = determineValidationType (aReference);
      final byte [] aContent = aResolver.read (aResolved);
      if (aContent.length == 0)
        return aboutArtifact (aReference, aError, CODE_ARTIFACT_CORRUPT, sResourceID, "Artifact is empty").build ();
      aArtifacts.add (new ResolvedArtifact (aReference, aType, aContent));
      // The hash proves which version of the artifact was applied
      return aboutArtifact (aReference,
                            CTStandardSeverity.NONE,
                            CODE_ARTIFACTS_RETRIEVED,
                            sResourceID,
                            "Artifact retrieved").locationAttribute (Detection.ATTR_ARTIFACT_TYPE, aType.getID ())
                                                 .hash (ReadResource.hashHex (aContent))
                                                 .build ();
    }
    catch (final ArtifactResolver.AccessDeniedException ex)
    {
      LOGGER.error ("Rejected artifact reference " + aReference.getValidationArtifactReference (), ex);
      return aboutArtifact (aReference, aError, CODE_ARTIFACT_ACCESS_DENIED, sResourceID, ex.getMessage ()).exception (
                                                                                                                       ex)
                                                                                                           .build ();
    }
    catch (final IOException ex)
    {
      LOGGER.error ("Could not read artifact " + aReference.getValidationArtifactReference (), ex);
      return aboutArtifact (aReference,
                            aError,
                            CODE_ARTIFACT_MISSING,
                            sResourceID,
                            "Artifact could not be read: " + ex.getMessage ()).exception (ex).build ();
    }
    catch (final IllegalArgumentException ex)
    {
      return aboutArtifact (aReference,
                            aError,
                            CODE_ARTIFACT_CORRUPT,
                            sResourceID,
                            "Artifact is not usable: " + ex.getMessage ()).exception (ex).build ();
    }
  }
}
