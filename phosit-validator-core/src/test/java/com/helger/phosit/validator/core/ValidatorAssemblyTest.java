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
package com.helger.phosit.validator.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.conformatron.api.model.conformance.CTDecision;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.helger.phosit.validator.core.config.ScenarioSet;
import com.helger.phosit.validator.core.repo.UriHelper;
import com.helger.phosit.validator.testdata.TestResources;

/**
 * The two assemblies of the {@link ConformanceValidator}: over the scenarios of a configuration,
 * and over one scenario built at runtime from a Schematron (ad hoc).
 */
public class ValidatorAssemblyTest
{

  private static ScenarioSet simpleConfiguration ()
  {
    return TestHelper.load (TestResources.Simple.SCENARIOS);
  }

  @Test
  public void testTheEngineOverAConfiguration ()
  {
    // the shared test repository lives inside an archive, so this engine is allowed to resolve into
    // one
    final ConformanceValidator engine = new ConformanceValidator (simpleConfiguration ().scenarios (), true);

    final ValidationResult result = engine.validate (TestHelper.read (TestResources.Simple.SIMPLE_VALID));

    assertThat (result).isNotNull ();
    assertThat (result.isCompleted ()).isTrue ();
    assertThat (result.getDecision ()).isEqualTo (CTDecision.ACCEPT);
  }

  @Test
  public void testTheEngineOverASingleSchematron ()
  {
    final ConformanceValidator engine = ConformanceValidator.adHoc (UriHelper.resolve (TestResources.Simple.REPOSITORY_URI,
                                                                                       "simple.sch",
                                                                                       true), true);

    assertThat (engine.validate (TestHelper.read (TestResources.Simple.SIMPLE_VALID)).isConformant ()).isTrue ();
    assertThat (engine.validate (TestHelper.read (TestResources.Simple.SCHEMATRON_INVALID)).isConformant ()).isFalse ();
  }

  @Test
  public void testTheEngineOverASchematronInTheFileSystem (@TempDir final Path tempDir) throws IOException
  {
    // without the archive permission the schematron has to be a real file
    final Path schematron = tempDir.resolve ("simple.sch");
    try (final InputStream in = UriHelper.resolve (TestResources.Simple.REPOSITORY_URI, "simple.sch", true)
                                         .toURL ()
                                         .openStream ())
    {
      Files.write (schematron, in.readAllBytes ());
    }

    final ValidationResult result = ConformanceValidator.adHoc (schematron.toUri (), false)
                                                        .validate (TestHelper.read (TestResources.Simple.SIMPLE_VALID));

    assertThat (result.isCompleted ()).isTrue ();
    assertThat (result.isConformant ()).isTrue ();
  }
}
