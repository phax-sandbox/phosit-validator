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
import java.util.function.Predicate;

import org.conformatron.api.model.detection.CTDetection;
import org.conformatron.api.model.detection.CTDetectionList;
import org.conformatron.api.model.detection.CTSeverity;
import org.conformatron.api.model.detection.CTStandardSeverity;
import org.jspecify.annotations.NonNull;

/**
 * Immutable list of detections.
 *
 * @param detections
 *        the detections
 * @author Andreas Schmitz
 */
public record DetectionList (@NonNull List <CTDetection> detections) implements CTDetectionList
{
  public DetectionList
  {
    detections = List.copyOf (detections);
  }

  public static @NonNull DetectionList of (final CTDetection @NonNull... aDetections)
  {
    return new DetectionList (List.of (aDetections));
  }

  public @NonNull List <CTDetection> getAll ()
  {
    return detections;
  }

  public int getCount ()
  {
    return detections.size ();
  }

  public @NonNull List <CTDetection> getAll (@NonNull final Predicate <? super CTDetection> aFilter)
  {
    return detections.stream ().filter (aFilter).toList ();
  }

  public int getCount (@NonNull final Predicate <? super CTDetection> aFilter)
  {
    return (int) detections.stream ().filter (aFilter).count ();
  }

  public @NonNull CTSeverity getWorstSeverity ()
  {
    CTSeverity ret = CTStandardSeverity.NONE;
    for (final CTDetection aDetection : detections)
      ret = CTSeverity.getWorst (ret, aDetection.getSeverity ());
    return ret;
  }
}
