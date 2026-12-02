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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.phosit.validator.core.config.Scenario;
import com.helger.phosit.validator.core.config.ScenarioLoader;
import com.helger.phosit.validator.core.config.ScenarioSet;
import com.helger.phosit.validator.core.model.ReadResource;
import com.helger.phosit.validator.core.repo.ContentRepository;
import com.helger.phosit.validator.core.repo.EResolvingMode;
import com.helger.phosit.validator.scenario.v3.ResourceType;
import com.helger.phosit.validator.scenario.v3.ScenarioXmlType;
import com.helger.phosit.validator.scenario.v3.ValidateWithXmlSchemaType;
import com.helger.phosit.validator.testdata.TestResources;

/**
 * Shared objects of the tests. The shared test data lives inside an archive once the module is
 * packaged, so the tests explicitly allow resolving into archives.
 *
 * @author Andreas Penski
 */
public final class TestHelper
{
  private TestHelper ()
  {}

  public static @NonNull ReadResource read (@NonNull final URI aURI)
  {
    return ReadResource.of (aURI);
  }

  public static @NonNull ScenarioSet load (@NonNull final URI aScenarios)
  {
    return new ScenarioLoader (aScenarios).repository (TestResources.Simple.REPOSITORY_URI)
                                          .resolveInArchive (true)
                                          .load ();
  }

  public static @NonNull ConformanceValidator engine (@NonNull final URI aScenarios)
  {
    return new ConformanceValidator (load (aScenarios).scenarios (), true);
  }

  public static @NonNull ContentRepository createRepository ()
  {
    return new ContentRepository (TestResources.Simple.REPOSITORY_URI, EResolvingMode.STRICT_RELATIVE, true);
  }

  /**
   * @return a scenario validating against <code>simple.xsd</code>; without match it applies
   *         unconditionally
   */
  public static @NonNull Scenario createScenario (@NonNull final String sName, @Nullable final String sMatch)
  {
    final ScenarioXmlType aDeclaration = new ScenarioXmlType ();
    aDeclaration.setName (sName);
    aDeclaration.setMatch (sMatch);
    final ResourceType aResource = new ResourceType ();
    aResource.setName ("default");
    aResource.setLocation ("simple.xsd");
    final ValidateWithXmlSchemaType aSchemas = new ValidateWithXmlSchemaType ();
    aSchemas.addResource (aResource);
    aDeclaration.setValidateWithXmlSchema (aSchemas);
    return new Scenario (aDeclaration, null, createRepository (), Map.of (), null);
  }

  public static byte @NonNull [] cvr (@NonNull final ValidationResult aResult)
  {
    try (final ByteArrayOutputStream aOS = new ByteArrayOutputStream ())
    {
      aResult.writeCVR (aOS);
      return aOS.toByteArray ();
    }
    catch (final IOException ex)
    {
      throw new UncheckedIOException (ex);
    }
  }

  public static @NonNull String cvrString (@NonNull final ValidationResult aResult)
  {
    return new String (cvr (aResult), StandardCharsets.UTF_8);
  }
}
