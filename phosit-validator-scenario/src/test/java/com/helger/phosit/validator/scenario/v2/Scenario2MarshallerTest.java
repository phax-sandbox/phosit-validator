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
package com.helger.phosit.validator.scenario.v2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.helger.io.resource.ClassPathResource;
import com.helger.base.io.stream.StreamHelper;
import com.helger.phosit.validator.scenario.MockScenarios;

/**
 * Test class for class {@link Scenario2Marshaller}.
 *
 * @author Philip Helger
 */
public final class Scenario2MarshallerTest
{
  private static String _sample ()
  {
    return StreamHelper.getAllBytesAsString (new ClassPathResource (MockScenarios.V2_SAMPLE), StandardCharsets.UTF_8);
  }

  @Test
  public void testReadSample ()
  {
    final Scenarios aScenarios = MockScenarios.readV2 ();
    assertNotNull (aScenarios);
    assertEquals ("2.0.0", aScenarios.getFrameworkVersion ());
    assertEquals ("Sample-TestSuite", aScenarios.getName ());
    assertEquals ("QA", aScenarios.getAuthor ());
    assertEquals ("2017-08-08", aScenarios.getDate ().toString ());
    assertEquals (2, aScenarios.getScenario ().size ());

    final ScenarioType aSimple = aScenarios.getScenario ().get (0);
    assertEquals ("Simple", aSimple.getName ());
    assertEquals ("org.kosit.validator.test:simple:1.0.0", aSimple.getId ());
    assertEquals ("/test:simple", aSimple.getMatch ());
    assertEquals ("count(//test:rejected) = 0", aSimple.getAcceptMatch ());
    assertEquals (1, aSimple.getNamespace ().size ());
    assertEquals ("test", aSimple.getNamespace ().get (0).getPrefix ());
    assertEquals ("simple.xsd", aSimple.getValidateWithXmlSchema ().getResource ().get (0).getLocation ());
    assertEquals (1, aSimple.getValidateWithSchematron ().size ());

    // The severity overrides are declared with the rule set
    final ValidateWithSchematron aRules = aSimple.getValidateWithSchematron ().get (0);
    assertEquals ("org.kosit.validator.test:simple-rules:1.0.0:compiled", aRules.getResource ().getId ());
    assertEquals (ErrorLevelType.WARNING, aRules.getCustomLevel ().get (0).getLevel ());
    assertEquals (List.of ("BR-01", "BR-02"), aRules.getCustomLevel ().get (0).getValue ());

    final ScenarioType aSchemaOnly = aScenarios.getScenario ().get (1);
    assertEquals ("SchemaOnly", aSchemaOnly.getName ());
    assertTrue (aSchemaOnly.getValidateWithSchematron ().isEmpty ());
  }

  @Test
  public void testRoundTrip ()
  {
    final Scenarios aOriginal = MockScenarios.readV2 ();
    final Scenario2Marshaller aMarshaller = new Scenario2Marshaller ();
    final String sXML = aMarshaller.getAsString (aOriginal);
    assertTrue (sXML.contains (Scenario2Marshaller.NAMESPACE_URI));
    assertTrue (sXML.contains ("id=\"org.kosit.validator.test:simple-rules:1.0.0:compiled\""));
    assertEquals (sXML, aMarshaller.getAsString (aMarshaller.read (sXML)));
  }

  @Test
  public void testRejectIDThatIsNoCoordinate ()
  {
    assertNull (new Scenario2Marshaller ().read (_sample ().replace ("org.kosit.validator.test:simple:1.0.0",
                                                                    "not a coordinate")));
  }

  @Test
  public void testRejectSchemaViolation ()
  {
    assertNull (new Scenario2Marshaller ().read ("<scenarios xmlns=\"" + Scenario2Marshaller.NAMESPACE_URI + "\"/>"));
  }

  @Test
  public void testRejectDoctype ()
  {
    final String sXML = _sample ();
    final int nRoot = sXML.indexOf ("<scenarios");
    final String sEvil = sXML.substring (0, nRoot) +
                         "<!DOCTYPE scenarios [<!ENTITY xxe SYSTEM \"file:///etc/hosts\">]>" +
                         sXML.substring (nRoot).replace ("<author>QA</author>", "<author>&xxe;</author>");
    assertNull (new Scenario2Marshaller ().read (sEvil));
  }
}
