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
package com.helger.phosit.validator.scenario.convert;

import java.util.List;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.diagnostics.error.list.ErrorList;
import com.helger.phosit.validator.scenario.v3.Scenarios;

/**
 * The result of a migration of a scenario configuration to version 3.
 *
 * @param outcome
 *        how the migration ended
 * @param rootNamespace
 *        the namespace of the root element of the source. <code>null</code> if it has none, or is no XML at all.
 * @param proposals
 *        the coordinates proposed for what the source leaves without one
 * @param findings
 *        what the check of the version 3 configuration reported
 * @param converted
 *        the configuration of version 3, only present for {@link EMigrationOutcome#CONVERTED}
 * @author Andreas Schmitz
 */
public record MigrationResult (@NonNull EMigrationOutcome outcome,
                               @Nullable String rootNamespace,
                               @NonNull List <CoordinateProposal> proposals,
                               @NonNull ErrorList findings,
                               @Nullable Scenarios converted)
{
  public boolean isConverted ()
  {
    return outcome == EMigrationOutcome.CONVERTED;
  }
}
