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
package com.helger.phosit.validator.scenario;

import org.jspecify.annotations.Nullable;

import com.helger.annotation.style.UsedInGeneratedCode;

import jakarta.xml.bind.annotation.adapters.XmlAdapter;

/**
 * Trims all <code>xs:string</code> values of the scenario configurations.
 *
 * @author Philip Helger
 */
@UsedInGeneratedCode
public class AdapterStringTrim extends XmlAdapter <String, String>
{
  @Override
  public @Nullable String unmarshal (@Nullable final String sValue)
  {
    return sValue == null ? null : sValue.trim ();
  }

  @Override
  public @Nullable String marshal (@Nullable final String sValue)
  {
    return unmarshal (sValue);
  }
}
