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

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.helger.phosit.validator.core.model.ReadResource;

/**
 * Tests the CVR profile against hand written reports: the two shapes a run can produce (a cancelled
 * and a completed one) have to pass, and every rule has to catch the mistake it is there for. The
 * fixtures are deliberately minimal - each invalid one differs from a valid report in exactly the
 * one respect its rule is about.
 */
public class CVRProfileTest
{

  private static byte [] read (final String name)
  {
    try (final InputStream input = CVRProfileTest.class.getResourceAsStream ("/cvr/" + name))
    {
      if (input == null)
      {
        throw new IllegalStateException ("Test fixture '" + name + "' is not on the test classpath");
      }
      return input.readAllBytes ();
    }
    catch (final IOException e)
    {
      throw new UncheckedIOException (e);
    }
  }

  private static CVRProfile.Result validate (final String name)
  {
    return CVRProfile.validate (ReadResource.of (name, read (name)));
  }

  @Test
  public void testTheProfileArtifactsAreOnTheClasspath ()
  {
    assertThat (CVRProfile.getSchema ()).isNotNull ();
    assertThat (CVRProfile.XSD.exists ()).isTrue ();
    assertThat (CVRProfile.SCHEMATRON.exists ()).isTrue ();
  }

  @ParameterizedTest
  @CsvSource ({ "valid-cancelled.xml", "valid-completed.xml" })
  public void testAValidReportPassesBothChecks (final String fixture)
  {
    final CVRProfile.Result result = validate (fixture);

    assertThat (result.schema ().getAll ()).isEmpty ();
    assertThat (result.schematron ().getAllErrors ()).isEmpty ();
    assertThat (result.containsNoError ()).isTrue ();
  }

  @ParameterizedTest
  @CsvSource ({ "invalid-cancelled-but-conformant.xml, cancelled-is-not-conformant",
                "invalid-completed-without-conformance.xml, completed-has-conformance",
                "invalid-unknown-creator.xml, step-canonical-creator",
                "invalid-steps-out-of-order.xml, steps-in-pipeline-order",
                "invalid-digest-count-mismatch.xml, digest-error-count-matches",
                "invalid-unknown-cvr-attribute.xml, known-cvr-attribute",
                "invalid-dom-payload-with-source-encoding.xml, payload-source-encoding",
                "invalid-schema-outside-apply-rules.xml, schema-only-on-apply-rules",
                "invalid-hash-outside-context.xml, hash-in-context" })
  public void testAProfileViolationIsCaughtByItsOwnRule (final String filename, final String assertionId)
  {
    final CVRProfile.Result result = validate (filename);

    // the fixtures are valid XVRL - what they violate is the profile, not the format
    assertThat (result.schema ().getAll ()).isEmpty ();
    assertThat (result.containsNoError ()).isFalse ();
    assertThat (result.schematron ().getAll ()).extracting ("code").contains (assertionId);
  }

  @Test
  public void testAReportThatIsNotXvrlIsRejectedByTheSchema ()
  {
    final String notXvrl = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><nonsense/>";
    final CVRProfile.Result result = CVRProfile.validate (ReadResource.utf8 ("not-xvrl.xml", notXvrl));

    assertThat (result.schema ().getAll ()).isNotEmpty ();
    assertThat (result.containsNoError ()).isFalse ();
    // the schema already settled it, so the profile Schematron never ran
    assertThat (result.schematron ()).isNull ();
  }
}
