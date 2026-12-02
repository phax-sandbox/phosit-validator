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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.helger.diagnostics.error.level.EErrorLevel;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.phosit.validator.scenario.MockScenarios;
import com.helger.phosit.validator.scenario.ScenarioHelper;
import com.helger.phosit.validator.scenario.v2.Scenario2Marshaller;
import com.helger.phosit.validator.scenario.v3.DescriptionListType;
import com.helger.phosit.validator.scenario.v3.DescriptionType;
import com.helger.phosit.validator.scenario.v3.ErrorLevelType;
import com.helger.phosit.validator.scenario.v3.ObjectFactory;
import com.helger.phosit.validator.scenario.v3.ResourceType;
import com.helger.phosit.validator.scenario.v3.Scenario3Marshaller;
import com.helger.phosit.validator.scenario.v3.ScenarioXmlType;
import com.helger.phosit.validator.scenario.v3.Scenarios;
import com.helger.phosit.validator.scenario.v3.ValidateWithXmlSchemaType;

/**
 * Test class for class {@link ScenarioConverter}.
 *
 * @author Philip Helger
 */
public final class ScenarioConverterTest
{
  private static Scenarios _readV2AsV3 ()
  {
    return ScenarioConverter.toVersion3 (MockScenarios.readV2 ());
  }

  private static void _addCoordinates (final Scenarios aScenarios)
  {
    CoordinateProposals.apply (aScenarios, "org.example", "1.0");
  }

  @Test
  public void testVersion2ToVersion3 ()
  {
    final Scenarios aScenarios = _readV2AsV3 ();
    assertEquals ("Sample-TestSuite", aScenarios.getName ());
    assertEquals ("QA", aScenarios.getAuthor ());
    assertEquals ("2.0.0", aScenarios.getFrameworkVersion ());
    assertEquals ("2017-08-08", aScenarios.getLastModificationDate ().toString ());
    assertNull (aScenarios.getValidFromDate ());
    assertEquals (1, aScenarios.getDescription ().getContent ().size ());
    assertEquals (2, aScenarios.getScenarioXmlOrScenarioPdf ().size ());

    final ScenarioXmlType aSimple = (ScenarioXmlType) aScenarios.getScenarioXmlOrScenarioPdf ().get (0);
    // The id attribute of version 2 holds the coordinate; the second scenario of the sample declares none
    assertEquals ("org.kosit.validator.test:simple:1.0.0", ScenarioHelper.getCoordinateID (aSimple));
    assertNull (ScenarioHelper.getCoordinateID (aScenarios.getScenarioXmlOrScenarioPdf ().get (1)));
    assertEquals ("Simple", aSimple.getName ());
    assertEquals ("/test:simple", aSimple.getMatch ());
    assertEquals ("count(//test:rejected) = 0", aSimple.getAcceptMatch ());
    assertEquals ("http://validator.kosit.de/test-sample", aSimple.getNamespace ().get (0).getValue ());
    assertEquals ("simple.xsd", aSimple.getValidateWithXmlSchema ().getResource ().get (0).getLocation ());

    final var aSchematron = aSimple.getValidateWithSchematron ().get (0);
    assertEquals ("simple.xsl", aSchematron.getResource ().getLocation ());
    assertEquals (ErrorLevelType.WARNING, aSchematron.getCustomLevel ().get (0).getLevel ());
    assertEquals (List.of ("BR-01", "BR-02"), aSchematron.getCustomLevel ().get (0).getRules ());
  }

  @Test
  public void testVersion2RoundTripIsLossless ()
  {
    final var aOriginal = MockScenarios.readV2 ();
    final ErrorList aErrors = new ErrorList ();
    final var aConverted = ScenarioConverter.toVersion2 (ScenarioConverter.toVersion3 (aOriginal), aErrors);

    assertTrue (aErrors.isEmpty (), aErrors.toString ());
    final Scenario2Marshaller aMarshaller = new Scenario2Marshaller ();
    assertEquals (aMarshaller.getAsString (aOriginal), aMarshaller.getAsString (aConverted));
  }

  @Test
  public void testCheckReportsAnUnparsableCoordinateAsWarning ()
  {
    final ErrorList aErrors = new ErrorList ();
    ScenarioConverter.checkVersion3 (MockScenarios.readV3 (MockScenarios.V3_PLAYGROUND), aErrors);

    assertFalse (aErrors.containsAtLeastOneError ());
    final var aWarnings = MockScenarios.messages (aErrors, EErrorLevel.WARN);
    assertEquals (1, aWarnings.size ());
    assertTrue (aWarnings.get (0).contains ("fr.afie:factur-x:1.09.2"));
  }

  @Test
  public void testDescriptionOfCustomLevelIsReportedAsDropped ()
  {
    final ErrorList aErrors = new ErrorList ();
    ScenarioConverter.toVersion2 (MockScenarios.readV3 (MockScenarios.V3_REPOSITORIES), aErrors);

    assertTrue (MockScenarios.messages (aErrors, EErrorLevel.WARN)
                             .containsAny (x -> x.contains ("Dropping the description of a custom level")));
  }

  @Test
  public void testVersion3ToVersion2ReportsEveryLoss ()
  {
    final ErrorList aErrors = new ErrorList ();
    ScenarioConverter.toVersion2 (MockScenarios.readV3 (MockScenarios.V3_PLAYGROUND), aErrors);

    final var aRealErrors = MockScenarios.messages (aErrors, EErrorLevel.ERROR);
    assertEquals (1, aRealErrors.size ());
    assertTrue (aRealErrors.get (0).contains ("framework version"));
    final var aWarnings = MockScenarios.messages (aErrors, EErrorLevel.WARN);
    assertEquals (1, aWarnings.size ());
    assertTrue (aWarnings.get (0).contains ("Dropping the pdf scenario 'Factur-X basic'"));
    // The coordinates survive in the id attribute, so only the valid from date is lost
    final var aInfos = MockScenarios.messages (aErrors, EErrorLevel.INFO);
    assertEquals (1, aInfos.size ());
    assertTrue (aInfos.get (0).contains ("Dropping the valid from date '2026-09-20'"));
  }

  @Test
  public void testVersion3ToVersion2WritesAValidDocument ()
  {
    final Scenarios aSource = MockScenarios.readV3 (MockScenarios.V3_PLAYGROUND);
    aSource.setFrameworkVersion ("2.0.0");

    final ErrorList aErrors = new ErrorList ();
    final var aConverted = ScenarioConverter.toVersion2 (aSource, aErrors);
    assertFalse (aErrors.containsAtLeastOneError ());
    assertEquals (1, aConverted.getScenario ().size ());

    // Writing validates against the XML Schema of version 2
    final String sXML = new Scenario2Marshaller ().getAsString (aConverted);
    assertNotNull (sXML);
    assertTrue (sXML.contains ("Peppol Billing BIS 3 - UBL Invoice"));
    assertFalse (sXML.contains ("Factur-X basic"));
    assertFalse (sXML.contains ("groupId"));
  }

  @Test
  public void testVersion2ToVersion3ReportsTheMissingCoordinates ()
  {
    final ErrorList aErrors = new ErrorList ();
    ScenarioConverter.checkVersion3 (_readV2AsV3 (), aErrors);

    // The second scenario and both XML Schemas of the sample declare no id
    final var aRealErrors = MockScenarios.messages (aErrors, EErrorLevel.ERROR);
    assertEquals (3, aRealErrors.size ());
    assertTrue (aRealErrors.containsOnly (x -> x.contains ("has no DVR coordinate")));
    // Writing validates, so the incomplete configuration can not be written
    assertNull (new Scenario3Marshaller ().getAsString (_readV2AsV3 ()));
  }

  @Test
  public void testVersion2ToVersion3WritesAValidDocumentOnceTheCoordinatesAreSet ()
  {
    final Scenarios aScenarios = _readV2AsV3 ();
    _addCoordinates (aScenarios);

    final ErrorList aErrors = new ErrorList ();
    ScenarioConverter.checkVersion3 (aScenarios, aErrors);
    assertTrue (aErrors.isEmpty ());

    final String sXML = new Scenario3Marshaller ().getAsString (aScenarios);
    assertTrue (sXML.contains ("<groupId>org.example</groupId>"));
    assertTrue (sXML.contains ("<scenarioXml>"));
    assertFalse (sXML.contains ("<scenarioPdf>"));
    // Version 3 declares the severity overrides with the rule set, the rule IDs in an element of their own
    assertTrue (sXML.contains ("<customLevel level=\"warning\"><rules>BR-01 BR-02</rules></customLevel>"), sXML);
  }

  @Test
  public void testDescriptionIntoBothVersions ()
  {
    final ObjectFactory aOF = new ObjectFactory ();
    final DescriptionListType aOl = new DescriptionListType ();
    aOl.getLi ().addAll (List.of ("first", "second"));
    final DescriptionListType aUl = new DescriptionListType ();
    aUl.getLi ().addAll (List.of ("one", "two"));
    final DescriptionType aDescription = new DescriptionType ();
    aDescription.getContent ().add ("free text");
    aDescription.getContent ().add (aOF.createDescriptionTypeP ("a paragraph"));
    aDescription.getContent ().add (aOF.createDescriptionTypeOl (aOl));
    aDescription.getContent ().add (aOF.createDescriptionTypeUl (aUl));

    final ResourceType aSchema = new ResourceType ();
    ScenarioHelper.setCoordinateID (aSchema, "org.example:schema:1.0");
    aSchema.setName ("Schema");
    aSchema.setLocation ("foo.xsd");
    final ValidateWithXmlSchemaType aSchemas = new ValidateWithXmlSchemaType ();
    aSchemas.addResource (aSchema);
    final ScenarioXmlType aScenario = new ScenarioXmlType ();
    ScenarioHelper.setCoordinateID (aScenario, "org.example:scenario:1.0");
    aScenario.setName ("Only for the schema");
    aScenario.setMatch ("/foo");
    aScenario.setValidateWithXmlSchema (aSchemas);

    final Scenarios aScenarios = new Scenarios ();
    aScenarios.setName ("Description test");
    aScenarios.setFrameworkVersion ("2.0.0");
    aScenarios.setLastModificationDate (LocalDate.of (2026, 8, 28));
    aScenarios.setDescription (aDescription);
    aScenarios.getScenarioXmlOrScenarioPdf ().add (aScenario);

    // Version 2 has no free text, so it becomes a paragraph
    final String sXML2 = new Scenario2Marshaller ().getAsString (ScenarioConverter.toVersion2 (aScenarios,
                                                                                               new ErrorList ()));
    assertTrue (sXML2.contains ("<p>free text</p>"), sXML2);
    assertTrue (sXML2.contains ("<p>a paragraph</p>"));
    assertTrue (sXML2.contains ("<li>first</li>"));
    assertTrue (sXML2.contains ("<li>one</li>"));

    // Version 3 keeps the free text as it is
    final String sXML3 = new Scenario3Marshaller ().getAsString (aScenarios);
    assertTrue (sXML3.contains ("free text<p>a paragraph</p>"), sXML3);
  }
}
