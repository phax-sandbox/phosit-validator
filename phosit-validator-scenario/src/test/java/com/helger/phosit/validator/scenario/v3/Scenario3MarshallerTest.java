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
package com.helger.phosit.validator.scenario.v3;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.helger.phosit.validator.scenario.MockScenarios;

/**
 * Test class for class {@link Scenario3Marshaller}.
 *
 * @author Philip Helger
 */
public final class Scenario3MarshallerTest
{
  @Test
  public void testReadPlayground ()
  {
    final Scenarios aScenarios = MockScenarios.readV3 (MockScenarios.V3_PLAYGROUND);
    assertEquals ("Pr\u00fcftool-Konfiguration Peppol BIS", aScenarios.getName ());
    assertEquals ("KoSIT", aScenarios.getAuthor ());
    assertEquals ("2026-05-20", aScenarios.getLastModificationDate ().toString ());
    assertEquals ("2026-09-20", aScenarios.getValidFromDate ().toString ());
    assertNull (aScenarios.getFrameworkVersion ());
    assertEquals (2, aScenarios.getScenarioXmlOrScenarioPdf ().size ());

    final ScenarioXmlType aXml = (ScenarioXmlType) aScenarios.getScenarioXmlOrScenarioPdf ().get (0);
    assertEquals ("org.peppol", aXml.getGroupId ());
    assertEquals ("invoice-bis3", aXml.getArtifactId ());
    assertEquals ("2026.5", aXml.getVersion ());
    assertNull (aXml.getClassifier ());
    assertEquals ("Peppol Billing BIS 3 - UBL Invoice", aXml.getName ());
    assertEquals (2, aXml.getNamespace ().size ());
    assertTrue (aXml.getMatch ().startsWith ("/invoice:Invoice["));
    assertEquals ("org.oasis", aXml.getValidateWithXmlSchema ().getResource ().get (0).getGroupId ());
    assertEquals (3, aXml.getValidateWithSchematron ().size ());
    assertEquals ("renzo", aXml.getValidateWithSchematron ().get (2).getResource ().getVersion ());

    final ScenarioPdfType aPdf = (ScenarioPdfType) aScenarios.getScenarioXmlOrScenarioPdf ().get (1);
    assertEquals ("fr.afie", aPdf.getGroupId ());
    assertEquals ("1.09.2", aPdf.getVersion ());
    assertEquals (2, aPdf.getRequirements ().getRequirement ().size ());
    assertEquals ("pdf-a3", aPdf.getRequirements ().getRequirement ().get (0).getId ());
    assertEquals ("org.cefact:cii:d22b", aPdf.getXmlScenarioRef ().getId ());

    // The configuration description is free text, the scenario description consists of "p" elements
    assertEquals (1, aScenarios.getDescription ().getContent ().size ());
    assertTrue (((String) aScenarios.getDescription ().getContent ().get (0)).contains ("Peppol BIS 3.0.21"));
    assertTrue (aXml.getDescription ().getContent ().size () >= 2);
  }

  @Test
  public void testRoundTrip ()
  {
    for (final String sPath : new String [] { MockScenarios.V3_PLAYGROUND, MockScenarios.V3_REPOSITORIES })
    {
      final Scenario3Marshaller aMarshaller = new Scenario3Marshaller ();
      final String sXML = aMarshaller.getAsString (MockScenarios.readV3 (sPath));
      assertTrue (sXML.contains (Scenario3Marshaller.NAMESPACE_URI));
      assertEquals (sXML, aMarshaller.getAsString (aMarshaller.read (sXML)));
    }
  }

  @Test
  public void testRejectSchemaViolation ()
  {
    assertNull (new Scenario3Marshaller ().read ("<scenarios xmlns=\"" + Scenario3Marshaller.NAMESPACE_URI + "\"/>"));
  }
}
