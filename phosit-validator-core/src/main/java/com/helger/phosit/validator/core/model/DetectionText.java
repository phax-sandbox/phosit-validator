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

import java.util.List;
import java.util.Locale;

import org.conformatron.api.model.detection.CTDetectionText;
import org.jspecify.annotations.NonNull;

/**
 * A locale independent detection text.
 *
 * @param text
 *        the text
 * @author Andreas Schmitz
 */
public record DetectionText (@NonNull String text) implements CTDetectionText
{
  public @NonNull List <Locale> getAllLocales ()
  {
    return List.of (Locale.ROOT);
  }

  public @NonNull String getDisplayText (final Locale aContentLocale)
  {
    return text;
  }
}
