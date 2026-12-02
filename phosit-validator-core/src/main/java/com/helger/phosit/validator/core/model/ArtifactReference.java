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
package com.helger.phosit.validator.core.model;

import java.net.URI;

import org.conformatron.api.model.validation.CTValidationArtifactReference;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.base.string.StringHelper;

/**
 * An artifact as a scenario declares it.
 *
 * @param reference
 *        the location
 * @param artifactID
 *        the declared coordinate, if any
 * @param compilerID
 *        the declared Schematron processor, if any
 * @param repository
 *        the name of the repository it is resolved in, if any
 * @author Andreas Schmitz
 */
public record ArtifactReference (@NonNull URI reference,
                                 @Nullable String artifactID,
                                 @Nullable String compilerID,
                                 @Nullable String repository) implements CTValidationArtifactReference
{
  public ArtifactReference
  {
    artifactID = StringHelper.getNotEmpty (artifactID, (String) null);
    compilerID = compilerID == null || compilerID.isBlank () ? null : compilerID;
    repository = StringHelper.getNotEmpty (repository, (String) null);
  }

  public static @NonNull ArtifactReference of (@NonNull final String sReference)
  {
    return of (sReference, null);
  }

  public static @NonNull ArtifactReference of (@NonNull final String sReference, @Nullable final String sCompilerID)
  {
    return new ArtifactReference (URI.create (sReference), null, sCompilerID, null);
  }

  public @NonNull URI getValidationArtifactReference ()
  {
    return reference;
  }

  /** @return What a report names the artifact by: the coordinate, or else the location. */
  public static @NonNull String getReportedID (@NonNull final CTValidationArtifactReference aReference)
  {
    if (aReference instanceof final ArtifactReference aDeclared && aDeclared.artifactID != null)
      return aDeclared.artifactID;
    return aReference.getValidationArtifactReference ().toString ();
  }
}
