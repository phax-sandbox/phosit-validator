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
package com.helger.phosit.validator.testdata;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.jspecify.annotations.NonNull;

/**
 * Locates the shared test data of this artifact on the classpath.
 *
 * @author Philip Helger
 */
public final class TestData
{
  /** The archive of the test data, created on first use only. */
  private static final class Archive
  {
    static final Path PATH;

    static
    {
      final Path aSource = _codeSource ();
      PATH = Files.isDirectory (aSource) ? _pack (aSource) : aSource;
    }
  }

  private TestData ()
  {}

  private static @NonNull URI _toURI (@NonNull final String sPath)
  {
    final URL aResource = TestData.class.getResource ("/" + sPath);
    if (aResource == null)
      throw new IllegalStateException ("Test data resource not found on the classpath: '" + sPath + "'");
    try
    {
      return aResource.toURI ();
    }
    catch (final URISyntaxException ex)
    {
      throw new IllegalStateException ("Test data resource has a malformed URL: " + aResource, ex);
    }
  }

  /**
   * @param sPath
   *        the path relative to the root of the test data, e.g. <code>examples/simple/scenarios.xml</code>
   * @return the URI of the file
   */
  public static @NonNull URI file (@NonNull final String sPath)
  {
    return _toURI (sPath);
  }

  /**
   * @param sPath
   *        the path relative to the root of the test data. The trailing slash is mandatory, otherwise relative artifacts
   *        would resolve into the parent directory.
   * @return the URI of the directory
   */
  public static @NonNull URI dir (@NonNull final String sPath)
  {
    if (!sPath.endsWith ("/"))
      throw new IllegalArgumentException ("Directory path must end with '/': '" + sPath + "'");
    return _toURI (sPath);
  }

  /**
   * @return A URI below an existing test data directory that deliberately does not exist, for negative tests.
   */
  public static @NonNull URI missing (@NonNull final String sDirPath, @NonNull final String sName)
  {
    // Deliberately not URI.resolve: that fails for opaque "jar:" URIs
    return URI.create (dir (sDirPath).toASCIIString () + sName);
  }

  private static @NonNull Path _codeSource ()
  {
    final CodeSource aSource = TestData.class.getProtectionDomain ().getCodeSource ();
    if (aSource == null)
      throw new IllegalStateException ("The test data does not report a code source to build an archive from");
    try
    {
      return Path.of (aSource.getLocation ().toURI ());
    }
    catch (final URISyntaxException ex)
    {
      throw new IllegalStateException ("The test data has a malformed code source: " + aSource.getLocation (), ex);
    }
  }

  /** Pack the directory into a temporary jar, including the directory entries. */
  private static @NonNull Path _pack (@NonNull final Path aDirectory)
  {
    try
    {
      final Path ret = Files.createTempFile ("validator-test-data", ".jar");
      ret.toFile ().deleteOnExit ();
      final List <Path> aEntries;
      try (final Stream <Path> aWalk = Files.walk (aDirectory))
      {
        aEntries = aWalk.filter (x -> !x.equals (aDirectory)).toList ();
      }
      try (final ZipOutputStream aZOS = new ZipOutputStream (Files.newOutputStream (ret)))
      {
        for (final Path aEntry : aEntries)
        {
          final boolean bDirectory = Files.isDirectory (aEntry);
          final String sName = aDirectory.relativize (aEntry).toString ().replace ('\\', '/');
          aZOS.putNextEntry (new ZipEntry (bDirectory ? sName + "/" : sName));
          if (!bDirectory)
            Files.copy (aEntry, aZOS);
          aZOS.closeEntry ();
        }
      }
      return ret;
    }
    catch (final IOException ex)
    {
      throw new UncheckedIOException ("Can not pack the test data into an archive", ex);
    }
  }

  /**
   * @param sPath
   *        the path relative to the root of the test data, e.g. <code>simple/packaged/repository/</code>
   * @return the <code>jar:</code> URI of the artifact. The test data is packed on demand, because whether this module is
   *         a jar on the classpath depends on the build.
   */
  public static @NonNull URI inArchive (@NonNull final String sPath)
  {
    // Resolved against the classpath as well, so that a typo fails here
    _toURI (sPath);
    return URI.create ("jar:" + Archive.PATH.toUri () + "!/" + sPath);
  }
}
