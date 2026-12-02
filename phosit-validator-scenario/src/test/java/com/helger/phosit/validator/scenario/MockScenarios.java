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

import java.util.Locale;

import org.jspecify.annotations.NonNull;

import com.helger.collection.commons.ICommonsList;
import com.helger.diagnostics.error.level.EErrorLevel;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.io.resource.ClassPathResource;
import com.helger.phosit.validator.scenario.v2.Scenario2Marshaller;
import com.helger.phosit.validator.scenario.v3.Scenario3Marshaller;

public final class MockScenarios
{
  public static final String V2_SAMPLE = "sample-scenarios.xml";
  public static final String V3_PLAYGROUND = "scenario-playground/scenarios-v3.xml";
  public static final String V3_REPOSITORIES = "scenario-playground/scenarios-v3-repositories.xml";

  private MockScenarios ()
  {}

  public static com.helger.phosit.validator.scenario.v2.@NonNull Scenarios readV2 ()
  {
    return new Scenario2Marshaller ().read (new ClassPathResource (V2_SAMPLE));
  }

  public static com.helger.phosit.validator.scenario.v3.@NonNull Scenarios readV3 (@NonNull final String sPath)
  {
    return new Scenario3Marshaller ().read (new ClassPathResource (sPath));
  }

  public static @NonNull ICommonsList <String> messages (@NonNull final ErrorList aErrors,
                                                         @NonNull final EErrorLevel eLevel)
  {
    return aErrors.getAllMapped (x -> x.getErrorLevel () == eLevel, x -> x.getErrorText (Locale.ROOT));
  }
}
