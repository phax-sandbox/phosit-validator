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

import org.conformatron.api.model.detection.CTDetectionLocation;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.xml.sax.SAXParseException;

/**
 * Where a detection applies to.
 *
 * @param resourceId
 *        the resource
 * @param lineNumber
 *        1-based, anything below 1 means none
 * @param columnNumber
 *        1-based, anything below 1 means none
 * @param xpath
 *        selects the node
 * @param href
 *        where the subject of the detection can be retrieved from
 * @author Andreas Schmitz
 */
public record DetectionLocation (@Nullable String resourceId,
                                 int lineNumber,
                                 int columnNumber,
                                 @Nullable String xpath,
                                 @Nullable String href) implements CTDetectionLocation
{
  public DetectionLocation
  {
    if (lineNumber <= 0)
      lineNumber = ILLEGAL_NUMBER;
    if (columnNumber <= 0)
      columnNumber = ILLEGAL_NUMBER;
  }

  public static @NonNull DetectionLocation of (@Nullable final String sResourceID)
  {
    return new DetectionLocation (sResourceID, ILLEGAL_NUMBER, ILLEGAL_NUMBER, null, null);
  }

  public static @NonNull DetectionLocation ofXPath (@Nullable final String sResourceID, @Nullable final String sXPath)
  {
    return new DetectionLocation (sResourceID, ILLEGAL_NUMBER, ILLEGAL_NUMBER, sXPath, null);
  }

  public static @NonNull DetectionLocation of (@Nullable final String sResourceID, @NonNull final SAXParseException ex)
  {
    return new DetectionLocation (sResourceID, ex.getLineNumber (), ex.getColumnNumber (), null, null);
  }

  public @Nullable String getResourceId ()
  {
    return resourceId;
  }

  public int getLineNumber ()
  {
    return lineNumber;
  }

  public int getColumnNumber ()
  {
    return columnNumber;
  }

  /** @return <code>true</code> if there is something beyond the resource. */
  public boolean isPositional ()
  {
    return hasLineNumber () || hasColumnNumber () || (xpath != null && !xpath.isBlank ()) || href != null;
  }
}
