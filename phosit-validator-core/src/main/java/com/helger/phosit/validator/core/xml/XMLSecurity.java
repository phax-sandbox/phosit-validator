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
package com.helger.phosit.validator.core.xml;

import java.io.Reader;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.Result;
import javax.xml.validation.SchemaFactory;

import org.jspecify.annotations.NonNull;
import org.xml.sax.SAXException;

import com.helger.annotation.concurrent.ThreadSafe;
import com.helger.xml.XMLFactory;
import com.helger.xml.EXMLParserFeature;

import net.sf.saxon.Configuration;
import net.sf.saxon.expr.XPathContext;
import net.sf.saxon.lib.CollectionFinder;
import net.sf.saxon.lib.Feature;
import net.sf.saxon.lib.FeatureKeys;
import net.sf.saxon.lib.OutputURIResolver;
import net.sf.saxon.lib.ResourceCollection;
import net.sf.saxon.lib.UnparsedTextURIResolver;
import net.sf.saxon.s9api.Processor;
import net.sf.saxon.trans.XPathException;

/**
 * The hardened XML infrastructure of the engine: the one Saxon {@link Processor}, DOM parsers and
 * schema factories.
 *
 * @author Andreas Penski
 */
@ThreadSafe
public final class XMLSecurity
{
  /** Refuses everything a stylesheet could use to reach outside of the document it is given. */
  public static final class SecureUriResolver implements CollectionFinder, OutputURIResolver, UnparsedTextURIResolver
  {
    public static final String MESSAGE = "Configuration error. Resolving is not allowed";

    private SecureUriResolver ()
    {}

    public Reader resolve (final URI aAbsoluteURI,
                           final String sEncoding,
                           final Configuration aConfig) throws XPathException
    {
      throw new IllegalStateException (MESSAGE);
    }

    public ResourceCollection findCollection (final XPathContext aContext, final String sCollectionURI)
    {
      throw new IllegalStateException (MESSAGE);
    }

    public OutputURIResolver newInstance ()
    {
      throw new IllegalStateException (MESSAGE);
    }

    public Result resolve (final String sHref, final String sBase)
    {
      throw new IllegalStateException (MESSAGE);
    }

    public void close (final Result aResult)
    {
      throw new IllegalStateException (MESSAGE);
    }
  }

  // Built in the class initializer, so that no thread can ever see a not yet hardened instance
  private static final Processor PROCESSOR = _createProcessor ();

  private XMLSecurity ()
  {}

  private static @NonNull Processor _createProcessor ()
  {
    final Processor ret = new Processor (false);
    final SecureUriResolver aResolver = new SecureUriResolver ();
    final Configuration aConfig = ret.getUnderlyingConfiguration ();
    aConfig.setCollectionFinder (aResolver);
    aConfig.getDefaultXsltCompilerInfo ().setOutputURIResolver (aResolver);
    aConfig.setUnparsedTextURIResolver (aResolver);

    ret.setConfigurationProperty (Feature.DTD_VALIDATION, Boolean.FALSE);
    ret.setConfigurationProperty (Feature.ENTITY_RESOLVER_CLASS, "");
    ret.setConfigurationProperty (Feature.XINCLUDE, Boolean.FALSE);
    ret.setConfigurationProperty (Feature.ALLOW_EXTERNAL_FUNCTIONS, Boolean.FALSE);

    // The parser Saxon creates itself
    _setParserFeature (ret, XMLConstants.FEATURE_SECURE_PROCESSING, true);
    _setParserFeature (ret, EXMLParserFeature.DISALLOW_DOCTYPE_DECL.getName (), true);
    _setParserFeature (ret, EXMLParserFeature.LOAD_EXTERNAL_DTD.getName (), false);
    _setParserFeature (ret, XMLConstants.ACCESS_EXTERNAL_DTD, false);
    return ret;
  }

  private static void _setParserFeature (@NonNull final Processor aProcessor,
                                         @NonNull final String sFeature,
                                         final boolean bValue)
  {
    aProcessor.setConfigurationProperty (FeatureKeys.XML_PARSER_FEATURE +
                                         URLEncoder.encode (sFeature, StandardCharsets.UTF_8),
                                         Boolean.valueOf (bValue));
  }

  /** @return The shared, hardened Saxon processor. */
  public static @NonNull Processor getProcessor ()
  {
    return PROCESSOR;
  }

  /** @return A new namespace aware DOM parser without DTD and external entity support. */
  public static @NonNull DocumentBuilder createDocumentBuilder ()
  {
    final DocumentBuilderFactory aFactory = XMLFactory.createDefaultDocumentBuilderFactory ();
    aFactory.setAttribute (XMLConstants.ACCESS_EXTERNAL_DTD, "");
    aFactory.setAttribute (XMLConstants.ACCESS_EXTERNAL_SCHEMA, "file");
    try
    {
      return aFactory.newDocumentBuilder ();
    }
    catch (final ParserConfigurationException ex)
    {
      throw new IllegalStateException ("Failed to create XML DocumentBuilder", ex);
    }
  }

  /**
   * @param sExternalSchemaSchemes
   *        the comma separated URL schemes schema documents may be loaded from
   * @return A new W3C XML Schema factory without external DTD access.
   * @throws IllegalStateException
   *         if the JAXP implementation does not support the security properties
   */
  public static @NonNull SchemaFactory createSchemaFactory (@NonNull final String sExternalSchemaSchemes)
  {
    final SchemaFactory ret = SchemaFactory.newInstance (XMLConstants.W3C_XML_SCHEMA_NS_URI);
    try
    {
      ret.setProperty (XMLConstants.ACCESS_EXTERNAL_DTD, "");
      ret.setProperty (XMLConstants.ACCESS_EXTERNAL_SCHEMA, sExternalSchemaSchemes);
    }
    catch (final SAXException ex)
    {
      throw new IllegalStateException ("Failed to secure the XML SchemaFactory. Maybe an unsupported JAXP implementation is used.",
                                       ex);
    }
    return ret;
  }
}
