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

import java.net.URI;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.concurrent.Immutable;

/**
 * {@link URI} handling that also works for URIs addressing something inside an archive, like
 * <code>jar:file:/some.jar!/dir/</code>. Such URIs are opaque, so {@link URI#resolve(URI)} and
 * {@link URI#normalize()} do not work on them.
 *
 * @author Philip Helger
 */
@Immutable
public final class UriHelper
{
  public static final String ARCHIVE_SEPARATOR = "!/";

  private UriHelper ()
  {}

  public static boolean isArchiveUri (@NonNull final URI aURI)
  {
    return aURI.isOpaque () && aURI.getRawSchemeSpecificPart ().contains (ARCHIVE_SEPARATOR);
  }

  /**
   * @return The URL an archive URI wraps (<code>file:/some.jar!/dir/</code>), any other URI
   *         unchanged.
   */
  public static @NonNull URI getHierarchicalUri (@NonNull final URI aURI)
  {
    return isArchiveUri (aURI) ? URI.create (aURI.getRawSchemeSpecificPart ()) : aURI;
  }

  /**
   * @param bResolveInArchive
   *        <code>true</code> to resolve into an archive base URI, which is opt in. Otherwise the
   *        reference is returned unchanged for an archive base, as {@link URI#resolve(URI)} does.
   * @return The resolved URI in the form of the base URI.
   */
  public static @NonNull URI resolve (@NonNull final URI aBase,
                                      @NonNull final URI aReference,
                                      final boolean bResolveInArchive)
  {
    if (!bResolveInArchive || !isArchiveUri (aBase) || aReference.isAbsolute ())
      return aBase.resolve (aReference);
    return _wrap (aBase.getScheme (), getHierarchicalUri (aBase).resolve (aReference));
  }

  public static @NonNull URI resolve (@NonNull final URI aBase,
                                      @NonNull final String sReference,
                                      final boolean bResolveInArchive)
  {
    return resolve (aBase, URI.create (sReference), bResolveInArchive);
  }

  public static @NonNull URI normalize (@NonNull final URI aURI)
  {
    return isArchiveUri (aURI) ? _wrap (aURI.getScheme (), getHierarchicalUri (aURI).normalize ()) : aURI.normalize ();
  }

  private static @NonNull URI _wrap (@NonNull final String sScheme, @NonNull final URI aHierarchical)
  {
    return URI.create (sScheme + ":" + aHierarchical.toASCIIString ());
  }
}
