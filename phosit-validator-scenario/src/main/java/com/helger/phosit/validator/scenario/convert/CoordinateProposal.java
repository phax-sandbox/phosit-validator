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

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonempty;

/**
 * A coordinate the conversion proposes for something that has none. It is what a report identifies the scenario and its
 * artifacts by, so it is a proposal for a human to confirm.
 *
 * @param subject
 *        what the coordinate is proposed for, as a reader of the configuration recognizes it
 * @param coordinateID
 *        the proposed coordinate as <code>group:artifact:version</code>
 * @author Andreas Schmitz
 */
public record CoordinateProposal (@NonNull @Nonempty String subject, @NonNull @Nonempty String coordinateID)
{
  @Override
  public String toString ()
  {
    return subject + " -> " + coordinateID;
  }
}
