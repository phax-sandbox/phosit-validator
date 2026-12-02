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
package com.helger.phosit.validator.core.repo;

import javax.xml.validation.SchemaFactory;

import org.jspecify.annotations.NonNull;

import com.helger.phosit.validator.core.xml.XMLSecurity;

/**
 * Defines where the artifacts of a scenario may be loaded from.
 *
 * @author Andreas Penski
 */
public enum EResolvingMode
{
  /** Only below the repository */
  STRICT_RELATIVE ("file"),
  /** Anywhere in the local file system */
  STRICT_LOCAL ("file"),
  /** Local and remote */
  ALLOW_REMOTE ("https,http,file");

  private final String m_sSchemaSchemes;

  EResolvingMode (@NonNull final String sSchemaSchemes)
  {
    m_sSchemaSchemes = sSchemaSchemes;
  }

  /**
   * @return A new hardened schema factory; a factory is not thread-safe, so every compilation needs
   *         its own.
   */
  public @NonNull SchemaFactory createSchemaFactory ()
  {
    return XMLSecurity.createSchemaFactory (m_sSchemaSchemes);
  }
}
