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
package com.helger.phosit.validator.xvrl;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.helger.phosit.validator.xvrl.jaxb.XvrlDigestType;
import com.helger.phosit.validator.xvrl.jaxb.XvrlMetadataType;
import com.helger.phosit.validator.xvrl.jaxb.XvrlReportsType;

/**
 * Test class for {@link XVRLMarshaller}.
 *
 * @author Philip Helger
 */
public final class XVRLMarshallerTest
{
  @Test
  public void testRoundTrip ()
  {
    final XvrlReportsType aReports = new XvrlReportsType ();
    aReports.setMetadata (new XvrlMetadataType ());
    aReports.addReportOrReportsOrDigest (new XvrlDigestType ());

    final String sXML = new XVRLMarshaller ().getAsString (aReports);
    assertNotNull (sXML);
    assertTrue (sXML.contains ("<reports xmlns=\"" + CXVRL.NAMESPACE_URI + "\""));
    assertNotNull (new XVRLMarshaller ().read (sXML));
  }
}
