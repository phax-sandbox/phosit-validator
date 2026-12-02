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
package com.helger.phosit.validator.core.report;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.XMLConstants;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import com.helger.io.resource.ClassPathResource;
import com.helger.phosit.validator.core.xml.XMLSecurity;
import com.helger.schematron.CSchematron;

/**
 * The CVR namespace is written down in three places - {@link CVRProfile#NAMESPACE_URI}, the schema
 * and the profile Schematron - and a report is only valid if all three agree. Changing it (the URN
 * is still a draft) must therefore fail here until every place is changed, instead of producing
 * reports that the profile rejects.
 */
public class CVRNamespaceTest
{

  private static Document parse (final ClassPathResource path) throws IOException, SAXException
  {
    try (final InputStream input = path.getInputStream ())
    {
      assertThat (input).as (path.getPath () + " on the classpath").isNotNull ();
      return XMLSecurity.createDocumentBuilder ().parse (input);
    }
  }

  private static String text (final ClassPathResource path) throws IOException
  {
    try (final InputStream input = path.getInputStream ())
    {
      assertThat (input).as (path.getPath () + " on the classpath").isNotNull ();
      return new String (input.readAllBytes (), StandardCharsets.UTF_8);
    }
  }

  @Test
  public void testTheSchemaDefinesTheProfileNamespace () throws Exception
  {
    final Element schema = parse (CVRProfile.XSD).getDocumentElement ();

    assertThat (schema.getNamespaceURI ()).isEqualTo (XMLConstants.W3C_XML_SCHEMA_NS_URI);
    assertThat (schema.getAttribute ("targetNamespace")).isEqualTo (CVRProfile.NAMESPACE_URI);
    // the prefix the schema refers to its own components with
    assertThat (schema.getAttribute ("xmlns:cvr")).isEqualTo (CVRProfile.NAMESPACE_URI);
  }

  @Test
  public void testTheSchematronBindsTheProfileNamespace () throws Exception
  {
    final NodeList bindings = parse (CVRProfile.SCHEMATRON).getElementsByTagNameNS (CSchematron.NAMESPACE_SCHEMATRON,
                                                                                    "ns");
    String cvr = null;
    for (int i = 0; i < bindings.getLength (); ++i)
    {
      final Element binding = (Element) bindings.item (i);
      if ("cvr".equals (binding.getAttribute ("prefix")))
      {
        cvr = binding.getAttribute ("uri");
      }
    }

    assertThat (cvr).as ("the cvr prefix the rules are written with").isEqualTo (CVRProfile.NAMESPACE_URI);
  }

  @Test
  public void testTheSchematronComparesAgainstTheProfileNamespaceOnly () throws Exception
  {
    final Matcher literal = Pattern.compile ("namespace-uri\\(\\)\\s*=\\s*'([^']*)'")
                                   .matcher (text (CVRProfile.SCHEMATRON));
    final List <String> compared = new ArrayList <> ();
    while (literal.find ())
    {
      compared.add (literal.group (1));
    }

    assertThat (compared).isNotEmpty ().containsOnly (CVRProfile.NAMESPACE_URI);
  }
}
