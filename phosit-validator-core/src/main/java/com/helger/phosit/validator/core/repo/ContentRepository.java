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
package com.helger.phosit.validator.core.repo;

import java.net.MalformedURLException;
import java.net.URI;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.xml.transform.Source;
import javax.xml.transform.TransformerException;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.xml.sax.SAXException;

import com.helger.annotation.concurrent.ThreadSafe;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.string.StringHelper;
import com.helger.phosit.validator.core.xml.XMLSecurity;
import com.helger.xml.transform.DefaultTransformURIResolver;

import net.sf.saxon.lib.ResourceRequest;
import net.sf.saxon.s9api.SaxonApiException;
import net.sf.saxon.s9api.XPathCompiler;
import net.sf.saxon.s9api.XPathExecutable;
import net.sf.saxon.s9api.XsltCompiler;
import net.sf.saxon.s9api.XsltExecutable;

/**
 * The artifacts of one repository: resolves and compiles XML Schemas, XSLTs, Schematrons and XPath
 * expressions. Compiled XML Schemas and Schematrons are cached.
 *
 * @author Andreas Penski
 */
@ThreadSafe
public class ContentRepository
{
  private static final record SchematronKey (@NonNull ESchematronCompiler eCompiler, @NonNull URI aURI)
  {}

  private static final Logger LOGGER = LoggerFactory.getLogger (ContentRepository.class);

  private final URI m_aRepository;
  private final EResolvingMode m_eMode;
  // null unless the mode is confined to the repository
  private final RelativeUriResolver m_aResolver;
  private final Map <URI, Schema> m_aSchemas = new ConcurrentHashMap <> ();
  private final Map <SchematronKey, XsltExecutable> m_aSchematrons = new ConcurrentHashMap <> ();

  public ContentRepository (@NonNull final URI aRepository)
  {
    this (aRepository, EResolvingMode.STRICT_RELATIVE, false);
  }

  /**
   * @param aRepository
   *        the base URI artifacts are resolved against
   * @param eMode
   *        where artifacts may be loaded from
   * @param bResolveInArchive
   *        <code>true</code> to resolve within a repository inside an archive; only relevant for
   *        {@link EResolvingMode#STRICT_RELATIVE}
   */
  public ContentRepository (@NonNull final URI aRepository,
                            @NonNull final EResolvingMode eMode,
                            final boolean bResolveInArchive)
  {
    ValueEnforcer.notNull (aRepository, "Repository");
    ValueEnforcer.notNull (eMode, "Mode");
    m_aRepository = aRepository;
    m_eMode = eMode;
    m_aResolver = eMode == EResolvingMode.STRICT_RELATIVE ? new RelativeUriResolver (aRepository, bResolveInArchive)
                                                          : null;
  }

  public @NonNull URI getRepository ()
  {
    return m_aRepository;
  }

  private @NonNull Source _resolve (@NonNull final URI aURI)
  {
    if (m_aResolver == null)
      return new StreamSource (m_aRepository.resolve (aURI).toASCIIString ());
    try
    {
      final ResourceRequest aRequest = new ResourceRequest ();
      aRequest.baseUri = m_aRepository.toString ();
      aRequest.relativeUri = aURI.toString ();
      return m_aResolver.resolve (aRequest);
    }
    catch (final TransformerException ex)
    {
      LOGGER.error ("Error resolving source " + aURI, ex);
      throw new IllegalStateException ("Can not resolve " + aURI + " in repository " + m_aRepository, ex);
    }
  }

  /**
   * @return The compiled XML Schema. A failed compilation is not cached, so a repaired artifact is
   *         picked up again.
   */
  public @NonNull Schema createSchema (@NonNull final URI aURI)
  {
    return m_aSchemas.computeIfAbsent (aURI, x -> {
      final Source aSource = _resolve (x);
      try
      {
        return m_eMode.createSchemaFactory ().newSchema (aSource);
      }
      catch (final SAXException ex)
      {
        throw new IllegalArgumentException ("Can not load schema from sources " + aSource.getSystemId (), ex);
      }
    });
  }

  private @NonNull XsltExecutable _compileXSLT (@NonNull final Source aSource, @NonNull final URI aURI)
  {
    final XsltCompiler aCompiler = XMLSecurity.getProcessor ().newXsltCompiler ();
    aCompiler.setErrorReporter (x -> {
      final String sMessage = "XSLT " + aURI + ": " + x.getMessage ();
      if (x.isWarning ())
        LOGGER.warn (sMessage);
      else
        LOGGER.error (sMessage);
    });
    if (m_aResolver != null)
      aCompiler.setResourceResolver (m_aResolver);
    try
    {
      return aCompiler.compile (aSource);
    }
    catch (final SaxonApiException ex)
    {
      throw new IllegalStateException ("Can not compile xslt executable for uri " + aURI, ex);
    }
  }

  /** @return The compiled XSLT. Not cached. */
  public @NonNull XsltExecutable loadXsltScript (@NonNull final URI aURI)
  {
    LOGGER.info ("Loading XSLT script from " + aURI);
    return _compileXSLT (_resolve (aURI), aURI);
  }

  private @NonNull XsltExecutable _compileSchematron (@NonNull final ESchematronCompiler eCompiler,
                                                      @NonNull final URI aURI)
  {
    LOGGER.info ("Compiling Schematron " + aURI + " using " + eCompiler.getDisplayName ());
    // Resolving checks the confinement; the Schematron itself is then read by the transpiler
    final String sSystemID = _resolve (aURI).getSystemId ();
    final Document aXSLT;
    try
    {
      // Includes: confined to the repository, else blocked for remote URLs unless the mode allows
      // them
      aXSLT = eCompiler.transpile (URI.create (sSystemID).toURL (),
                                   m_aResolver != null ? m_aResolver
                                                       : m_eMode == EResolvingMode.ALLOW_REMOTE ? new DefaultTransformURIResolver ().setAllowedRemoteSchemes ("http",
                                                                                                                                                              "https")
                                                                                                : null);
    }
    catch (final TransformerException | MalformedURLException | RuntimeException ex)
    {
      throw new IllegalStateException (eCompiler == ESchematronCompiler.ISO_SCHEMATRON ? "Error compiling ISO Schematron " +
                                                                                         aURI
                                                                                       : "Error compiling '" +
                                                                                         aURI +
                                                                                         "' using " +
                                                                                         eCompiler.getDisplayName (),
                                       ex);
    }
    return _compileXSLT (new DOMSource (aXSLT, sSystemID), aURI);
  }

  /**
   * @param sCompilerID
   *        an ID of {@link ESchematronCompiler}
   * @param aURI
   *        the Schematron
   * @return the compiled Schematron; cached
   */
  public @NonNull XsltExecutable loadSchematronXslt (@NonNull final String sCompilerID, @NonNull final URI aURI)
  {
    return m_aSchematrons.computeIfAbsent (new SchematronKey (ESchematronCompiler.getFromIDOrThrow (sCompilerID), aURI),
                                           x -> _compileSchematron (x.eCompiler (), x.aURI ()));
  }

  /**
   * @param sExpression
   *        the XPath expression
   * @param aNamespaces
   *        prefix to namespace URI
   * @return the compiled expression
   * @throws IllegalStateException
   *         if the expression does not compile
   */
  public static @NonNull XPathExecutable createXPath (@NonNull final String sExpression,
                                                      @Nullable final Map <String, String> aNamespaces)
  {
    try
    {
      final XPathCompiler aCompiler = XMLSecurity.getProcessor ().newXPathCompiler ();
      if (aNamespaces != null)
        aNamespaces.forEach (aCompiler::declareNamespace);
      return aCompiler.compile (sExpression);
    }
    catch (final SaxonApiException ex)
    {
      throw new IllegalStateException ("Can not compile xpath match expression '" +
                                       (StringHelper.isNotEmpty (sExpression) ? sExpression : "EMPTY EXPRESSION") +
                                       "'",
                                       ex);
    }
  }
}
