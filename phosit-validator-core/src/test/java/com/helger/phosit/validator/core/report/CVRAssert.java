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
package com.helger.phosit.validator.core.report;

import static org.assertj.core.api.Assertions.fail;

import com.helger.phosit.validator.core.model.ReadResource;

/**
 * Checks a generated report against the CVR profile of {@code validator-cvr} - the XVRL schema for
 * the structure, the profile Schematron for everything that makes an XVRL report a CVR report.
 * <p>
 * The ways to get this wrong are quiet ones: a required attribute we never knew about, an element
 * in the wrong order, an invented extension attribute, a digest that no longer matches the
 * detections it summarises. Reading the schema and the rules by hand finds those late; this finds
 * them on every test run.
 * </p>
 */
public final class CVRAssert
{

  private CVRAssert ()
  {
    // static utility
  }

  /**
   * Fails the calling test when the report violates the profile, listing every violation rather
   * than only the first - one structural mistake usually produces several, and seeing them together
   * is what makes them fixable.
   *
   * @param name
   *        the name the report is reported under
   * @param cvr
   *        the serialized report
   */
  public static void assertValidCvr (final String name, final byte [] cvr)
  {
    final var cvrRes = ReadResource.of (name, cvr);
    final var valResult = CVRProfile.validate (cvrRes);
    if (valResult.containsNoError ())
    {
      return;
    }
    fail ("The report does not satisfy the CVR profile:\n  " + valResult);
  }
}
