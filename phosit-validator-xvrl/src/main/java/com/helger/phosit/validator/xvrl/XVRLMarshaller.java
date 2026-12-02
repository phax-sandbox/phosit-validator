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

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.jaxb.GenericJAXBMarshaller;
import com.helger.phosit.validator.xvrl.jaxb.ObjectFactory;
import com.helger.phosit.validator.xvrl.jaxb.XvrlReportsType;
import com.helger.xml.namespace.MapBasedNamespaceContext;

/**
 * Reader and writer for XVRL documents with the root element <code>reports</code>. Reading and writing validates against
 * the XVRL XML Schema.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class XVRLMarshaller extends GenericJAXBMarshaller <XvrlReportsType>
{
  public XVRLMarshaller ()
  {
    super (XvrlReportsType.class, CXVRL.getAllXSDs (), new ObjectFactory ()::createReports);
    setFormattedOutput (true);
    setNamespaceContext (new MapBasedNamespaceContext ().setDefaultNamespaceURI (CXVRL.NAMESPACE_URI));
  }
}
