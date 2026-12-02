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

import org.conformatron.api.model.scenario.CTConformanceTarget;
import org.conformatron.api.model.scenario.CTScenarioMatch;
import org.conformatron.api.model.validation.CTValidationArtifactReference;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * A named group of rule sets conformance is evaluated against.
 *
 * @param targetID
 *        unique ID
 * @param targetName
 *        display name
 * @param ruleSetReferences
 *        the locations of the rule sets
 * @param acceptSelector
 *        XPath overriding the evaluation; not supported
 * @author Andreas Schmitz
 */
public record ConformanceTarget (@NonNull String targetID,
                                 @NonNull String targetName,
                                 @NonNull List <String> ruleSetReferences,
                                 @Nullable String acceptSelector) implements CTConformanceTarget
{
  public ConformanceTarget
  {
    ruleSetReferences = List.copyOf (ruleSetReferences);
  }

  /** @return The target covering all rule sets of a scenario. */
  public static @NonNull ConformanceTarget ofScenario (@NonNull final CTScenarioMatch aMatch)
  {
    return new ConformanceTarget (aMatch.getScenarioID (),
                                  aMatch.getScenarioName (),
                                  aMatch.getArtifactReferences ()
                                        .stream ()
                                        .map (CTValidationArtifactReference::getValidationArtifactReference)
                                        .map (Object::toString)
                                        .toList (),
                                  null);
  }

  public @NonNull String getTargetID ()
  {
    return targetID;
  }

  public @NonNull String getTargetName ()
  {
    return targetName;
  }

  public @NonNull List <String> getRuleSetReferences ()
  {
    return ruleSetReferences;
  }

  public @Nullable String getAcceptSelector ()
  {
    return acceptSelector;
  }
}
