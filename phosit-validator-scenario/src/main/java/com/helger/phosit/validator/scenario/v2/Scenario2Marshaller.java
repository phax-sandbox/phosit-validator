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

import javax.xml.namespace.QName;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.io.resource.ClassPathResource;
import com.helger.jaxb.GenericJAXBMarshaller;
import com.helger.xml.namespace.MapBasedNamespaceContext;

/**
 * Reader and writer for scenario configurations of version 2. Reading and writing validates against the XML Schema.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class Scenario2Marshaller extends GenericJAXBMarshaller <Scenarios>
{
  public static final String NAMESPACE_URI = "http://www.xoev.de/de/validator/framework/2/scenarios";
  public static final String XSD_PATH = "/schemas/scenarios-v2.xsd";

  public Scenario2Marshaller ()
  {
    super (Scenarios.class,
           new CommonsArrayList <> (new ClassPathResource (XSD_PATH, Scenario2Marshaller.class.getClassLoader ())),
           createSimpleJAXBElement (new QName (NAMESPACE_URI, "scenarios"), Scenarios.class));
    setNamespaceContext (new MapBasedNamespaceContext ().setDefaultNamespaceURI (NAMESPACE_URI));
  }
}
