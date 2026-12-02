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

import org.conformatron.api.model.action.CTStepResult;
import org.conformatron.api.model.detection.CTDetectionList;
import org.jspecify.annotations.NonNull;

/**
 * The outcome of one pipeline step.
 *
 * @param <T>
 *        what the step produces
 * @param status
 *        anything but success ends the run
 * @param value
 *        what was produced; partial or empty on failure
 * @param detections
 *        the contribution to the report
 * @author Andreas Schmitz
 */
public record StepResult <T> (@NonNull CTStepResult status, @NonNull T value, @NonNull CTDetectionList detections)
{
  public boolean isSuccess ()
  {
    return status == CTStepResult.SUCCESS;
  }
}
