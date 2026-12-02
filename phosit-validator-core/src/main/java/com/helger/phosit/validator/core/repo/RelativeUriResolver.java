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

import java.io.IOException;
import java.net.URI;

import javax.xml.transform.Source;
import javax.xml.transform.TransformerException;
import javax.xml.transform.URIResolver;
import javax.xml.transform.stream.StreamSource;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.concurrent.Immutable;

import net.sf.saxon.lib.ResourceRequest;
import net.sf.saxon.lib.ResourceResolver;
import net.sf.saxon.trans.XPathException;

/**
 * Resolves artifacts only if they are located below a base URI, the repository.
 *
 * @author Andreas Penski
 */
@Immutable
public class RelativeUriResolver implements URIResolver, ResourceResolver
{
  private final URI m_aBaseURI;
  private final boolean m_bResolveInArchive;

  public RelativeUriResolver (@NonNull final URI aBaseURI)
  {
    this (aBaseURI, false);
  }

  public RelativeUriResolver (@NonNull final URI aBaseURI, final boolean bResolveInArchive)
  {
    m_aBaseURI = aBaseURI;
    m_bResolveInArchive = bResolveInArchive;
  }

  private static @NonNull String _withoutFilePrefix (@NonNull final URI aURI)
  {
    return aURI.toASCIIString ().replaceAll ("file:/+", "");
  }

  public Source resolve (final String sHref, final String sBase) throws TransformerException
  {
    final URI aResolved = UriHelper.resolve (URI.create (sBase), sHref, m_bResolveInArchive);
    if (!_withoutFilePrefix (aResolved).startsWith (_withoutFilePrefix (m_aBaseURI)))
      throw new TransformerException ("The resolved transformation artifact " +
                                      aResolved +
                                      " is not within the configured repository " +
                                      m_aBaseURI);
    try
    {
      return new StreamSource (aResolved.toURL ().openStream (), aResolved.toASCIIString ());
    }
    catch (final IOException ex)
    {
      throw new TransformerException ("Can not resolve required '" + sHref + "'", ex);
    }
  }

  public Source resolve (final ResourceRequest aRequest) throws XPathException
  {
    try
    {
      return resolve (aRequest.relativeUri, aRequest.baseUri);
    }
    catch (final TransformerException ex)
    {
      throw new XPathException (ex);
    }
  }
}
