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
package com.helger.phosit.validator.core.config;

import java.util.List;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.base.enforce.ValueEnforcer;

/**
 * The scenarios of one configuration together with its identity.
 *
 * @param name
 *        the name of the configuration
 * @param author
 *        its author
 * @param date
 *        its date
 * @param definitionFile
 *        where it was read from
 * @param scenarios
 *        its scenarios in configuration order, at least one
 * @author Andreas Schmitz
 */
public record ScenarioSet (@NonNull String name,
                           @Nullable String author,
                           @Nullable String date,
                           @Nullable String definitionFile,
                           @NonNull @Nonempty List <Scenario> scenarios)
{
  public ScenarioSet
  {
    ValueEnforcer.notNull (name, "Name");
    scenarios = List.copyOf (scenarios);
    ValueEnforcer.notEmpty (scenarios, "Scenarios");
  }
}
