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

import org.conformatron.api.model.source.CTParsedValidationSourceXML;
import org.conformatron.api.model.source.CTReadResource;
import org.conformatron.api.model.source.CTValidationSource;
import org.conformatron.api.model.validation.CTSyntax;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Document;

/**
 * An XML document after parsing. The document is <code>null</code> if it is not well-formed; the
 * resource still identifies it.
 *
 * @param resource
 *        the read bytes
 * @param document
 *        the DOM, without line numbers
 * @author Andreas Schmitz
 */
public record ParsedXmlSource (@NonNull CTReadResource resource, @Nullable Document document) implements
                              CTParsedValidationSourceXML,
                              CTValidationSource
{
  public @NonNull ParsedXmlSource getSource ()
  {
    return this;
  }

  public @NonNull CTReadResource getReadResource ()
  {
    return resource;
  }

  public @NonNull CTSyntax getDetectedSyntax ()
  {
    return CTSyntax.XML;
  }

  public boolean isComplete ()
  {
    return false;
  }

  public @Nullable Document getAsDom ()
  {
    return document;
  }
}
