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
package com.helger.phosit.validator.scenario;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import com.helger.diver.api.coord.DVRCoordinate;
import com.helger.diver.api.version.DVRVersionException;
import com.helger.phosit.validator.scenario.v3.ResourceType;
import com.helger.phosit.validator.scenario.v3.ScenarioXmlType;

/**
 * Test class for class {@link ScenarioHelper}.
 *
 * @author Philip Helger
 */
public final class ScenarioHelperTest
{
  @Test
  public void testCoordinateKeepsTheRawParts ()
  {
    for (final String sID : new String [] { "org.cefact:cii:d22b",
                                            "fr.afie:factur-x:1.09.2",
                                            "org.example:doof:1.0.0",
                                            "a:b:1.2:c" })
    {
      final ScenarioXmlType aScenario = new ScenarioXmlType ();
      ScenarioHelper.setCoordinateID (aScenario, sID);
      assertEquals (sID, ScenarioHelper.getCoordinateID (aScenario));
    }
  }

  @Test
  public void testInvalidCoordinateIDIsIgnored ()
  {
    for (final String sID : new String [] { null, "", "org.cefact:cii", "a:b:c:d:e", "a::c" })
    {
      final ResourceType aResource = new ResourceType ();
      ScenarioHelper.setCoordinateID (aResource, sID);
      assertNull (ScenarioHelper.getCoordinateID (aResource));
    }
  }

  @Test
  public void testDVRCoordinate ()
  {
    assertDoesNotThrow ( () -> DVRCoordinate.parseOrThrow ("org.peppol:invoice-bis3:2026.5"));
    // Factur-X 1.09.2 - DVRVersion rejects the superfluous leading zero
    assertThrows (DVRVersionException.class, () -> DVRCoordinate.parseOrThrow ("fr.afie:factur-x:1.09.2"));
  }

  @Test
  public void testFindRepository ()
  {
    final var aScenarios = MockScenarios.readV3 (MockScenarios.V3_REPOSITORIES);
    assertEquals (2, aScenarios.getRepositories ().getRepository ().size ());

    final ScenarioXmlType aScenario = (ScenarioXmlType) aScenarios.getScenarioXmlOrScenarioPdf ().get (0);
    // Repository plus a location inside it: the ordinary case
    final ResourceType aSchema = aScenario.getValidateWithXmlSchema ().getResource ().get (0);
    assertEquals ("en16931", aSchema.getRepository ());
    assertEquals ("xsd/maindoc/UBL-Invoice-2.1.xsd", aSchema.getLocation ());
    assertEquals ("resources/en16931/1.3.13", ScenarioHelper.findRepository (aScenarios, aSchema).getLocation ());

    // No location: the repository is asked for the coordinate instead
    final ResourceType aByCoordinate = aScenario.getValidateWithSchematron ().get (0).getResource ();
    assertNull (aByCoordinate.getLocation ());
    assertEquals ("en16931", ScenarioHelper.findRepository (aScenarios, aByCoordinate).getName ());

    // A second repository, named by the resource that belongs to it
    final ResourceType aSecond = aScenario.getValidateWithSchematron ().get (1).getResource ();
    assertEquals ("resources/xrechnung/3.0.2", ScenarioHelper.findRepository (aScenarios, aSecond).getLocation ());

    // Outside every repository: no repository may be named, and none is found
    final ResourceType aOutside = aScenario.getValidateWithSchematron ().get (2).getResource ();
    assertEquals ("file:///opt/validator/local/house-rules.xsl", aOutside.getAbsoluteLocation ());
    assertNull (aOutside.getRepository ());
    assertNull (ScenarioHelper.findRepository (aScenarios, aOutside));
  }
}
