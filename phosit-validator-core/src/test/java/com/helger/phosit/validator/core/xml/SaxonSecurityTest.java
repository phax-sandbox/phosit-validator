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

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.stream.Collectors;

import javax.xml.transform.Source;
import javax.xml.transform.stream.StreamSource;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.phosit.validator.core.TestHelper;
import com.helger.phosit.validator.core.model.ParsedXmlSource;
import com.helger.phosit.validator.core.model.ReadResource;
import com.helger.phosit.validator.core.repo.RelativeUriResolver;
import com.helger.phosit.validator.core.step.StepParseDocument;
import com.helger.phosit.validator.core.step.StepResult;
import com.helger.phosit.validator.testdata.TestResources;

import net.sf.saxon.s9api.Processor;
import net.sf.saxon.s9api.SaxonApiException;
import net.sf.saxon.s9api.XdmDestination;
import net.sf.saxon.s9api.XsltCompiler;
import net.sf.saxon.s9api.XsltExecutable;
import net.sf.saxon.s9api.XsltTransformer;

/**
 * Tests various Saxon security settings.
 *
 * @author Andreas Penski
 */
public class SaxonSecurityTest
{

  private static final Logger LOGGER = LoggerFactory.getLogger (SaxonSecurityTest.class);

  @Test
  public void testEvilStylesheets () throws IOException
  {
    final Processor p = XMLSecurity.getProcessor ();
    for (int i = 1; i <= 5; i++)
    {
      try
      {
        final URL resource = SaxonSecurityTest.class.getResource ("/evil/evil" + i + ".xsl");
        final XsltCompiler compiler = p.newXsltCompiler ();
        final RelativeUriResolver resolver = new RelativeUriResolver (TestResources.Simple.REPOSITORY_URI);
        compiler.setURIResolver (resolver);
        final XsltExecutable executable = compiler.compile (new StreamSource (resource.openStream ()));
        final XsltTransformer transformer = executable.load ();
        final Source document = ReadResource.utf8 ("dummy", "<root/>").getAsSource ();
        // transformer.getUnderlyingController().setUnparsedTextURIResolver(resolver);
        transformer.setURIResolver (resolver);
        transformer.setSource (document);
        final XdmDestination result = new XdmDestination ();
        transformer.setDestination (result);
        transformer.transform ();

        // if this point is reached, the 'evil' element should at least not be filled with 'evil'
        // content!
        if (!result.getXdmNode ().getStringValue ().isBlank ())
        {
          fail ("Saxon configuration should prevent expansion within " + resource);
        }
      }
      catch (final SaxonApiException | RuntimeException e)
      {
        LOGGER.info ("Expected exception detected " + e.getMessage (), e);
      }
    }
  }

  @Test
  public void testXxe () throws URISyntaxException
  {
    final URL resource = SaxonSecurityTest.class.getResource ("/evil/xxe.xml");
    final StepResult <ParsedXmlSource> result = StepParseDocument.execute (TestHelper.read (resource.toURI ()));
    assertThat (result.isSuccess ()).isFalse ();
    assertThat (result.value () == null || result.value ().getParsedContent () == null).isTrue ();
    assertThat (result.detections ()
                      .getAll ()
                      .stream ()
                      .map (d -> d.getText ().getDisplayTextLocaleIndependent ())
                      .collect (Collectors.joining ())).contains ("http://apache.org/xml/features/disallow-doctype-dec");
  }
}
