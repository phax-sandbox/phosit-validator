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

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.xml.validation.Schema;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.helger.phosit.validator.core.TestHelper;
import com.helger.phosit.validator.testdata.TestResources;

import net.sf.saxon.s9api.XPathExecutable;
import net.sf.saxon.s9api.XsltExecutable;

/**
 * Tests the repository.
 *
 * @author Andreas Penski
 */
public class ContentRepositoryTest
{

  private ContentRepository repository;

  @BeforeEach
  public void setup ()
  {
    this.repository = TestHelper.createRepository ();
  }

  @Test
  public void aSchemaIsCompiledOnceAndThenServedFromTheCache ()
  {
    final Schema first = this.repository.createSchema (TestResources.Simple.SCHEMA);

    // a JAXP Schema is immutable and thread-safe, so recompiling it per document is pure cost
    assertThat (this.repository.createSchema (TestResources.Simple.SCHEMA)).isSameAs (first);
  }

  @Test
  public void aFailedCompilationIsNotRemembered ()
  {
    assertThrows (IllegalStateException.class, () -> this.repository.createSchema (TestResources.Simple.NOT_EXISTING));

    // the artifact may be repaired between runs, so the failure must not be cached
    assertThrows (IllegalStateException.class, () -> this.repository.createSchema (TestResources.Simple.NOT_EXISTING));
  }

  @Test
  public void schemasCompileFromManyThreadsThroughOneRepository () throws Exception
  {
    // one repository is shared by every request thread of the server. A SchemaFactory is not
    // thread-safe by its
    // own contract, so it must not be the same instance for two concurrent compilations
    final int threads = 16;
    final ExecutorService pool = Executors.newFixedThreadPool (threads);
    try
    {
      final CountDownLatch start = new CountDownLatch (1);
      final List <Future <Schema>> compiled = new ArrayList <> ();
      for (int i = 0; i < threads; i++)
      {
        compiled.add (pool.submit ( () -> {
          start.await ();
          return this.repository.createSchema (TestResources.Simple.SCHEMA);
        }));
      }
      start.countDown ();

      final List <Schema> schemas = new ArrayList <> ();
      for (final Future <Schema> future : compiled)
      {
        schemas.add (future.get (60, TimeUnit.SECONDS));
      }
      assertThat (schemas).hasSize (threads)
                          .doesNotContainNull ()
                          .allSatisfy (schema -> assertThat (schema).isSameAs (schemas.get (0)));
    }
    finally
    {
      pool.shutdownNow ();
    }
  }

  @Test
  public void testLoadXSLT ()
  {
    final XsltExecutable executable = this.repository.loadXsltScript (TestResources.Simple.REPORT_XSL);
    assertThat (executable).isNotNull ();
  }

  @Test
  public void testLoadXSLTNotExisting ()
  {
    assertThrows (IllegalStateException.class,
                  () -> this.repository.loadXsltScript (TestResources.Simple.NOT_EXISTING));
  }

  @Test
  public void testXpathCreation ()
  {
    XPathExecutable xPath = ContentRepository.createXPath ("//html", null);
    assertThat (xPath).isNotNull ();
    xPath = ContentRepository.createXPath ("//html", Collections.emptyMap ());
    assertThat (xPath).isNotNull ();
    final Map <String, String> namespace = new HashMap <> ();
    namespace.put ("html", "http://www.w3.org/1999/xhtml");
    xPath = ContentRepository.createXPath ("//html:html", namespace);
    assertThat (xPath).isNotNull ();
  }

  @Test
  public void testXpathCreationWithoutNamespace ()
  {
    assertThrows (IllegalStateException.class, () -> ContentRepository.createXPath ("//html:html", null));
  }

  @Test
  public void testIllegalXpath ()
  {
    assertThrows (IllegalStateException.class, () -> ContentRepository.createXPath ("not an xpath expression", null));
  }

  @Test
  public void loadFromJar ()
  {
    this.repository = new ContentRepository (TestResources.getJarRepository (), EResolvingMode.STRICT_RELATIVE, true);
    final XsltExecutable xsltExecutable = this.repository.loadXsltScript (URI.create ("report.xsl"));
    assertThat (xsltExecutable).isNotNull ();
    final Schema schema = this.repository.createSchema (URI.create ("main.xsd"));
    assertThat (schema).isNotNull ();
  }

  @Test
  public void loadSchematronXsltSchXslt ()
  {
    assertThat (repository.loadSchematronXslt (ESchematronCompiler.SCHXSLT.getID (), URI.create ("simple.sch")))
                                                                                                                .isNotNull ();
  }

  @Test
  public void loadSchematronXsltSchXslt2 ()
  {
    assertThat (repository.loadSchematronXslt (ESchematronCompiler.SCHXSLT2.getID (), URI.create ("simple-xslt3.sch")))
                                                                                                                       .isNotNull ();
  }

  @Test
  public void loadSchematronXsltIsoSch ()
  {
    assertThat (repository.loadSchematronXslt (ESchematronCompiler.ISO_SCHEMATRON.getID (), URI.create ("simple.sch")))
                                                                                                                       .isNotNull ();
  }

  @Test
  public void anUnknownCompilerIsRejected ()
  {
    assertThrows (IllegalArgumentException.class,
                  () -> this.repository.loadSchematronXslt ("bogus", URI.create ("simple.sch")));
  }

  @Test
  public void theCompilersCheckTheQueryBinding ()
  {
    // schxslt2 only accepts xslt3, schxslt only up to xslt3
    assertThrows (IllegalStateException.class,
                  () -> this.repository.loadSchematronXslt (ESchematronCompiler.SCHXSLT2.getID (),
                                                            URI.create ("simple.sch")));
  }

  @Test
  public void aSchematronWithoutQueryBindingIsCompiledAsXslt1 (@TempDir final Path dir) throws IOException
  {
    Files.writeString (dir.resolve ("old.sch"),
                       "<schema xmlns='http://purl.oclc.org/dsdl/schematron'><pattern><rule context='/'>" +
                                                "<assert test='root'>no root</assert></rule></pattern></schema>");
    assertThat (new ContentRepository (dir.toUri ()).loadSchematronXslt (ESchematronCompiler.SCHXSLT.getID (),
                                                                         URI.create ("old.sch"))).isNotNull ();
  }

  @Test
  public void includesOfASchematronAreConfinedToTheRepository (@TempDir final Path dir) throws IOException
  {
    final Path repo = Files.createDirectory (dir.resolve ("repository"));
    final String rules = "<pattern xmlns='http://purl.oclc.org/dsdl/schematron'><rule context='/'><assert test='root'>x</assert></rule></pattern>";
    Files.writeString (dir.resolve ("outside.sch"), rules);
    Files.writeString (repo.resolve ("inside.sch"), rules);
    for (final String name : List.of ("inside", "outside"))
    {
      Files.writeString (repo.resolve ("uses-" + name + ".sch"),
                         "<schema xmlns='http://purl.oclc.org/dsdl/schematron' queryBinding='xslt2'>" +
                                                                 "<include href='" +
                                                                 ("inside".equals (name) ? "" : "../") +
                                                                 name +
                                                                 ".sch'/></schema>");
    }
    final ContentRepository confined = new ContentRepository (repo.toUri ());
    for (final ESchematronCompiler compiler : List.of (ESchematronCompiler.SCHXSLT, ESchematronCompiler.ISO_SCHEMATRON))
    {
      assertThat (confined.loadSchematronXslt (compiler.getID (), URI.create ("uses-inside.sch"))).isNotNull ();
      assertThrows (IllegalStateException.class,
                    () -> confined.loadSchematronXslt (compiler.getID (), URI.create ("uses-outside.sch")));
    }
    // the local mode is not confined
    assertThat (new ContentRepository (repo.toUri (), EResolvingMode.STRICT_LOCAL, false).loadSchematronXslt (
                                                                                                              ESchematronCompiler.SCHXSLT.getID (),
                                                                                                              URI.create ("uses-outside.sch"))).isNotNull ();
  }

  @Test
  public void aSchematronWithADoctypeIsRejectedByEveryCompiler (@TempDir final Path dir) throws IOException
  {
    Files.writeString (dir.resolve ("secret.txt"), "secret");
    Files.writeString (dir.resolve ("xxe.sch"),
                       "<!DOCTYPE schema [<!ENTITY x SYSTEM 'secret.txt'>]>" +
                                                "<schema xmlns='http://purl.oclc.org/dsdl/schematron' queryBinding='xslt3'><pattern><rule context='/'>" +
                                                "<assert test='root'>&x;</assert></rule></pattern></schema>");
    final ContentRepository confined = new ContentRepository (dir.toUri ());
    for (final ESchematronCompiler compiler : ESchematronCompiler.values ())
    {
      assertThrows (IllegalStateException.class,
                    () -> confined.loadSchematronXslt (compiler.getID (), URI.create ("xxe.sch")));
    }
  }
}
