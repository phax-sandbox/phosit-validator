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

import org.conformatron.api.model.conformance.CTConformanceResult;
import org.conformatron.api.model.conformance.CTConformanceStatement;
import org.conformatron.api.model.scenario.CTConformanceTarget;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * The verdict for one target, derived from the detections of one rule set.
 *
 * @param target
 *        the target
 * @param result
 *        the verdict
 * @param rationale
 *        why
 * @author Andreas Schmitz
 */
public record ConformanceStatement (@NonNull CTConformanceTarget target,
                                    @NonNull CTConformanceResult result,
                                    @Nullable String rationale) implements CTConformanceStatement
{
  public @NonNull CTConformanceTarget getTarget ()
  {
    return target;
  }

  public @NonNull CTConformanceResult getResult ()
  {
    return result;
  }

  public @Nullable String getRationale ()
  {
    return rationale;
  }

  public boolean isAcceptSelectorApplied ()
  {
    return false;
  }
}
