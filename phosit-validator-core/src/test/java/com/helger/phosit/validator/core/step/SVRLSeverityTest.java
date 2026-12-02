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
package com.helger.phosit.validator.core.step;

import static org.junit.jupiter.api.Assertions.assertEquals;

import javax.xml.transform.stream.StreamSource;

import org.conformatron.api.model.detection.CTDetection;
import org.conformatron.api.model.detection.CTStandardSeverity;
import org.junit.jupiter.api.Test;

import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.phosit.validator.core.model.ReadResource;
import com.helger.phosit.validator.core.xml.XMLSecurity;

/**
 * Tests the SVRL severity mapping: <code>@role</code> takes precedence, <code>@flag</code> is the
 * fallback.
 *
 * @author Andreas Schmitz
 */
public final class SVRLSeverityTest
{
  private static CTDetection _apply (final String sAttributes) throws Exception
  {
    final String sXSLT = "<xsl:stylesheet version='2.0' xmlns:xsl='http://www.w3.org/1999/XSL/Transform' xmlns:svrl='http://purl.oclc.org/dsdl/svrl'>" +
                         "<xsl:template match='/'><svrl:schematron-output><svrl:failed-assert test='x' location='/' " +
                         sAttributes +
                         "><svrl:text>t</svrl:text></svrl:failed-assert></svrl:schematron-output></xsl:template></xsl:stylesheet>";
    return StepApplyRules.applySchematron (XMLSecurity.getProcessor ()
                                                      .newXsltCompiler ()
                                                      .compile (new StreamSource (new NonBlockingByteArrayInputStream (sXSLT.getBytes ()))),
                                           ReadResource.utf8 ("test.xml", "<a/>")).get (0);
  }

  @Test
  public void testSeverity () throws Exception
  {
    assertEquals (CTStandardSeverity.NONE, _apply ("flag='information'").getSeverity ());
    assertEquals (CTStandardSeverity.WARNING, _apply ("flag='warning'").getSeverity ());
    assertEquals (CTStandardSeverity.ERROR, _apply ("flag='fatal'").getSeverity ());
    assertEquals (CTStandardSeverity.WARNING, _apply ("role='warning' flag='fatal'").getSeverity ());
    assertEquals (CTStandardSeverity.ERROR, _apply ("").getSeverity ());
    assertEquals (StepApplyRules.CODE_FAILED_ASSERT, _apply ("").getCode ());
    assertEquals ("x1", _apply ("id='x1'").getCode ());
  }
}
