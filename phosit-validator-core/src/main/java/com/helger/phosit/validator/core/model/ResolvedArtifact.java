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

import org.conformatron.api.model.validation.CTCompiledValidationArtifact;
import org.conformatron.api.model.validation.CTResolvedValidationArtifact;
import org.conformatron.api.model.validation.CTValidationArtifactReference;
import org.conformatron.api.model.validation.CTValidationType;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * An artifact loaded from the repository.
 *
 * @param reference
 *        where it was loaded from
 * @param validationType
 *        its kind
 * @param content
 *        its bytes
 * @author Andreas Schmitz
 */
public record ResolvedArtifact (@NonNull CTValidationArtifactReference reference,
                                @NonNull CTValidationType validationType,
                                byte @NonNull [] content) implements CTResolvedValidationArtifact
{
  public @NonNull CTValidationArtifactReference getReference ()
  {
    return reference;
  }

  public @NonNull CTValidationType getValidationType ()
  {
    return validationType;
  }

  public byte @NonNull [] getContent ()
  {
    return content.clone ();
  }

  public @Nullable CTCompiledValidationArtifact <?> getCompiledArtifact ()
  {
    return null;
  }
}
