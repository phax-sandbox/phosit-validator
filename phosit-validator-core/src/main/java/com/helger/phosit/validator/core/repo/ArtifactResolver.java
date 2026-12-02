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
import java.io.InputStream;
import java.net.URI;
import java.util.Objects;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.string.StringHelper;

/**
 * Resolves artifact references of a scenario against its repository and loads them. A reference is
 * untrusted input, so the result must stay inside the repository; it never reaches the file system
 * or the network otherwise.
 *
 * @author Andreas Schmitz
 */
@Immutable
public final class ArtifactResolver
{
  /** Thrown when a reference resolves outside the repository. */
  public static class AccessDeniedException extends Exception
  {
    public AccessDeniedException (@NonNull final String sMessage)
    {
      super (sMessage);
    }
  }

  private final URI m_aRepository;
  private final boolean m_bResolveInArchive;
  // For an archive this is the URL of the archive plus the entry path
  private final URI m_aContainmentBase;

  public ArtifactResolver (@NonNull final URI aRepository)
  {
    this (aRepository, false);
  }

  /**
   * @param aRepository
   *        the absolute base URI of the repository
   * @param bResolveInArchive
   *        <code>true</code> to resolve into a repository inside an archive. Otherwise every
   *        reference into such a repository is rejected.
   */
  public ArtifactResolver (@NonNull final URI aRepository, final boolean bResolveInArchive)
  {
    ValueEnforcer.notNull (aRepository, "Repository");
    ValueEnforcer.isTrue (aRepository::isAbsolute,
                          () -> "repository must be an absolute URI, but was '" + aRepository.toASCIIString () + "'");
    final URI aNormalized = UriHelper.normalize (aRepository);
    m_aRepository = aNormalized.toString ().endsWith ("/") ? aNormalized : URI.create (aNormalized + "/");
    m_bResolveInArchive = bResolveInArchive;
    m_aContainmentBase = bResolveInArchive ? UriHelper.getHierarchicalUri (m_aRepository) : m_aRepository;
  }

  public @NonNull URI getRepository ()
  {
    return m_aRepository;
  }

  public @NonNull URI resolve (@NonNull final URI aReference) throws AccessDeniedException
  {
    final URI ret = UriHelper.normalize (UriHelper.resolve (m_aRepository, aReference, m_bResolveInArchive));
    if (!_isInsideRepository (ret))
      throw new AccessDeniedException ("Artifact reference '" +
                                       aReference +
                                       "' resolves outside the repository '" +
                                       m_aRepository +
                                       "'");
    return ret;
  }

  private boolean _isInsideRepository (@NonNull final URI aResolved)
  {
    // An archive is only unwrapped when reaching into it is allowed
    final URI aCandidate = m_bResolveInArchive ? UriHelper.getHierarchicalUri (aResolved) : aResolved;
    // Component based, because resolving drops an empty authority (file:///C:/ becomes file:/C:/)
    return Objects.equals (aCandidate.getScheme (), m_aContainmentBase.getScheme ()) &&
           Objects.equals (StringHelper.getNotEmpty (aCandidate.getAuthority (), (String) null),
                           StringHelper.getNotEmpty (m_aContainmentBase.getAuthority (), (String) null)) &&
           m_aContainmentBase.getPath () != null &&
           aCandidate.getPath () != null &&
           aCandidate.getPath ().startsWith (m_aContainmentBase.getPath ());
  }

  public byte @NonNull [] load (@NonNull final URI aReference) throws AccessDeniedException, IOException
  {
    return read (resolve (aReference));
  }

  /**
   * @return The content of a location obtained from {@link #resolve(URI)}; no confinement check of
   *         its own.
   */
  public byte @NonNull [] read (@NonNull final URI aResolved) throws IOException
  {
    try (final InputStream aIS = aResolved.toURL ().openStream ())
    {
      return aIS.readAllBytes ();
    }
  }
}
