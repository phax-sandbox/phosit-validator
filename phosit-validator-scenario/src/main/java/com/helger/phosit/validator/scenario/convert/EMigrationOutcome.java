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

/**
 * How a migration of a scenario configuration ended.
 *
 * @author Andreas Schmitz
 */
public enum EMigrationOutcome
{
  /** The configuration was converted. */
  CONVERTED,
  /** The configuration is written in version 3 already. */
  ALREADY_VERSION_3,
  /** The file is no scenario configuration of version 2. */
  NO_SCENARIO_CONFIGURATION,
  /** Coordinates are proposed, but nothing was converted, because nobody accepted them. */
  COORDINATES_PROPOSED,
  /** Version 3 can not express the configuration as it stands. */
  NOT_EXPRESSIBLE
}
