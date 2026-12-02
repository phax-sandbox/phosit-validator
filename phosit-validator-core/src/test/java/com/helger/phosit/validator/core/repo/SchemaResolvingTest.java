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
package com.helger.phosit.validator.core.repo;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.xml.sax.SAXParseException;

import com.helger.phosit.validator.testdata.TestResources;

/**
 * Tests what the schema factories of the resolving modes may load.
 *
 * @author Andreas Penski
 */
public final class SchemaResolvingTest
{
  @Test
  public void testRemoteReferencesAreRefusedLocally ()
  {
    for (final EResolvingMode eMode : new EResolvingMode [] { EResolvingMode.STRICT_RELATIVE,
                                                              EResolvingMode.STRICT_LOCAL })
    {
      final SAXParseException ex = assertThrows (SAXParseException.class,
                                                 () -> eMode.createSchemaFactory ()
                                                            .newSchema (TestResources.Resolving.SCHEMA_WITH_REMOTE_REFERENCE.toURL ()));
      assertTrue (ex.getMessage ().contains ("schema_reference"));
    }
  }

  @Test
  public void testLocalReferences () throws Exception
  {
    for (final EResolvingMode eMode : EResolvingMode.values ())
      assertNotNull (eMode.createSchemaFactory ().newSchema (TestResources.Resolving.SCHEMA_WITH_REFERENCE.toURL ()));
  }

  @Test
  public void testRemoteReferencesWhenAllowed () throws Exception
  {
    assertNotNull (EResolvingMode.ALLOW_REMOTE.createSchemaFactory ()
                                              .newSchema (TestResources.Resolving.SCHEMA_WITH_REMOTE_REFERENCE.toURL ()));
  }
}
