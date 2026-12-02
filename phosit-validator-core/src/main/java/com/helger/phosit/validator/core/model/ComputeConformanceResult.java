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

import org.conformatron.api.model.conformance.CTComputeConformanceResult;
import org.conformatron.api.model.conformance.CTConformanceStatement;
import org.conformatron.api.model.rule.CTApplyRulesResult;
import org.conformatron.api.model.rule.CTPreparedRuleSet;
import org.conformatron.api.model.source.CTParsedValidationSource;
import org.jspecify.annotations.NonNull;

/**
 * The conformance statement per rule set.
 *
 * @param applyRulesResult
 *        the evaluated findings
 * @param statements
 *        statement per rule set
 * @author Andreas Schmitz
 */
public record ComputeConformanceResult (@NonNull CTApplyRulesResult applyRulesResult,
                                        @NonNull LinkedHashMap <CTPreparedRuleSet, CTConformanceStatement> statements)
                                       implements
                                       CTComputeConformanceResult
{
  public @NonNull CTParsedValidationSource getParsedSource ()
  {
    return applyRulesResult.getParsedSource ();
  }

  public @NonNull CTApplyRulesResult getApplyRulesResult ()
  {
    return applyRulesResult;
  }

  public @NonNull LinkedHashMap <CTPreparedRuleSet, CTConformanceStatement> getStatementsByRuleSet ()
  {
    return new LinkedHashMap <> (statements);
  }
}
