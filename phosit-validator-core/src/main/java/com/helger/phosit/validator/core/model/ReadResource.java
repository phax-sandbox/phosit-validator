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
package com.helger.phosit.validator.core.model;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import org.conformatron.api.model.source.CTReadResource;
import org.conformatron.api.model.source.CTResource;
import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;

/**
 * A resource that was read into memory, with the SHA-512 hash of its content.
 *
 * @author Philip Helger
 */
@Immutable
public final class ReadResource implements CTReadResource, CTResource
{
  public static final String HASH_ALGORITHM_NAME = "SHA-512";

  private final String m_sName;
  private final byte [] m_aBytes;
  private final byte [] m_aHash;

  private ReadResource (@NonNull @Nonempty final String sName, final byte @NonNull [] aBytes)
  {
    ValueEnforcer.notNull (sName, "Name");
    ValueEnforcer.notNull (aBytes, "Bytes");
    m_sName = sName;
    m_aBytes = aBytes;
    m_aHash = _digest (aBytes);
  }

  private static byte @NonNull [] _digest (final byte @NonNull [] aBytes)
  {
    try
    {
      return MessageDigest.getInstance (HASH_ALGORITHM_NAME).digest (aBytes);
    }
    catch (final NoSuchAlgorithmException ex)
    {
      throw new IllegalStateException ("Unknown hash algorithm name '" + HASH_ALGORITHM_NAME + "'", ex);
    }
  }

  /** @return The hex encoded SHA-512 hash of the bytes. */
  public static @NonNull String hashHex (final byte @NonNull [] aBytes)
  {
    return HexFormat.of ().formatHex (_digest (aBytes));
  }

  public static @NonNull ReadResource of (@NonNull @Nonempty final String sName, final byte @NonNull [] aBytes)
  {
    return new ReadResource (sName, aBytes.clone ());
  }

  public static @NonNull ReadResource utf8 (@NonNull @Nonempty final String sName, @NonNull final String sContent)
  {
    return new ReadResource (sName, sContent.getBytes (StandardCharsets.UTF_8));
  }

  /** @return The stream read to its end and closed. */
  public static @NonNull ReadResource of (@NonNull @Nonempty final String sName,
                                          @NonNull final InputStream aIS) throws IOException
  {
    try (aIS)
    {
      return new ReadResource (sName, aIS.readAllBytes ());
    }
  }

  /** @return The file, named by its absolute path. */
  public static @NonNull ReadResource of (@NonNull final File aFile)
  {
    try
    {
      return new ReadResource (aFile.getAbsolutePath (), Files.readAllBytes (aFile.toPath ()));
    }
    catch (final IOException ex)
    {
      throw new UncheckedIOException (ex);
    }
  }

  /** @return The content behind the URI, named by its external form. */
  public static @NonNull ReadResource of (@NonNull final URI aURI)
  {
    try
    {
      final var aURL = aURI.toURL ();
      return of (aURL.toExternalForm (), aURL.openStream ());
    }
    catch (final IOException ex)
    {
      throw new UncheckedIOException (ex);
    }
  }

  public @NonNull @Nonempty String getName ()
  {
    return m_sName;
  }

  public long getLength ()
  {
    return m_aBytes.length;
  }

  public @NonNull ReadResource getSource ()
  {
    return this;
  }

  public @NonNull InputStream getInputStream ()
  {
    return new NonBlockingByteArrayInputStream (m_aBytes);
  }

  public @NonNull InputStream getSourceStream ()
  {
    return getInputStream ();
  }

  public @NonNull @Nonempty String getHashAlgorithmName ()
  {
    return HASH_ALGORITHM_NAME;
  }

  public byte @NonNull [] getHashBytes ()
  {
    return m_aHash.clone ();
  }
}
