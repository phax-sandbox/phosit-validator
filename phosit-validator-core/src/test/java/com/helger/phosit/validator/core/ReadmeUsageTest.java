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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.conformatron.api.model.conformance.CTDecision;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.helger.phosit.validator.core.config.ScenarioLoader;
import com.helger.phosit.validator.core.config.ScenarioSet;
import com.helger.phosit.validator.core.model.ReadResource;
import com.helger.phosit.validator.core.report.CVRProfile;
import com.helger.phosit.validator.xvrl.jaxb.XvrlReportsType;

/**
 * Mirrors the code of the README.
 *
 * @author Philip Helger
 */
public final class ReadmeUsageTest
{
  @Test
  public void testUsage (@TempDir final Path aDir) throws IOException
  {
    final Path aRepository = Files.createDirectory (aDir.resolve ("repository"));
    final Path aXSD = Files.writeString (aRepository.resolve ("doc.xsd"),
                                         "<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'><xs:element name='doc' type='xs:string'/></xs:schema>");
    final Path aSchematron = Files.writeString (aRepository.resolve ("doc.sch"),
                                                "<schema xmlns='http://purl.oclc.org/dsdl/schematron' queryBinding='xslt2'><pattern><rule context='/doc'>" +
                                                                                 "<assert test='string(.)' id='filled'>The document is empty</assert></rule></pattern></schema>");
    final Path aScenarioFile = Files.writeString (aDir.resolve ("scenarios.xml"),
                                                  "<scenarios xmlns='urn:kosit:validator:scenario:3'><name>n</name><lastModificationDate>2026-01-01</lastModificationDate>" +
                                                                                  "<scenarioXml><groupId>g</groupId><artifactId>a</artifactId><version>1</version><name>Doc</name><match>/doc</match>" +
                                                                                  "<validateWithXmlSchema><resource><groupId>g</groupId><artifactId>x</artifactId><version>1</version><name>x</name><location>doc.xsd</location></resource></validateWithXmlSchema>" +
                                                                                  "</scenarioXml></scenarios>");
    final Path aDocument = Files.writeString (aDir.resolve ("doc.xml"), "<doc>content</doc>");
    final Path aReport = aDir.resolve ("report.xml");

    final ScenarioSet aScenarios = new ScenarioLoader (aScenarioFile.toUri ()).repository (aRepository.toUri ())
                                                                              .load ();
    final ConformanceValidator aValidator = new ConformanceValidator (aScenarios);

    final ValidationResult aResult = aValidator.validate (ReadResource.of (aDocument.toFile ()));
    final CTDecision eDecision = aResult.getDecision ();
    final String sRationale = aResult.getRationale ();

    try (final OutputStream aOS = Files.newOutputStream (aReport))
    {
      aResult.writeCVR (aOS);
    }
    final XvrlReportsType aCVR = aResult.getAsCVR ();

    final CVRProfile.Result aCheck = CVRProfile.validate (ReadResource.of (aReport.toFile ()));

    final ConformanceValidator aAdHoc = ConformanceValidator.adHoc (List.of (aXSD.toUri (), aSchematron.toUri ()),
                                                                    null,
                                                                    false);

    assertEquals (CTDecision.ACCEPT, eDecision);
    assertNotNull (sRationale);
    assertNotNull (aCVR);
    assertTrue (aCheck.containsNoError ());
    assertEquals (CTDecision.ACCEPT, aAdHoc.validate (ReadResource.of (aDocument.toFile ())).getDecision ());
    assertEquals (CTDecision.REJECT, aAdHoc.validate (ReadResource.utf8 ("empty.xml", "<doc/>")).getDecision ());
  }
}
