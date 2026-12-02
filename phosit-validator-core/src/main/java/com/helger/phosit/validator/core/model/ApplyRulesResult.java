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

import java.util.LinkedHashMap;

import org.conformatron.api.model.detection.CTDetectionList;
import org.conformatron.api.model.rule.CTApplyRulesResult;
import org.conformatron.api.model.rule.CTPreparedRuleSet;
import org.conformatron.api.model.source.CTParsedValidationSource;
import org.jspecify.annotations.NonNull;

/**
 * The detections per applied rule set, in execution order.
 *
 * @param parsedSource
 *        the validated document
 * @param results
 *        detections per rule set
 * @author Andreas Schmitz
 */
public record ApplyRulesResult (@NonNull CTParsedValidationSource parsedSource,
                                @NonNull LinkedHashMap <CTPreparedRuleSet, CTDetectionList> results) implements
                               CTApplyRulesResult
{
  public @NonNull CTParsedValidationSource getParsedSource ()
  {
    return parsedSource;
  }

  public @NonNull LinkedHashMap <CTPreparedRuleSet, CTDetectionList> getResultsByRuleSet ()
  {
    return new LinkedHashMap <> (results);
  }
}
