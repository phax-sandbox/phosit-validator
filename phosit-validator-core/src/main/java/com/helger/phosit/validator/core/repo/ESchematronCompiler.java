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
import java.net.URL;
import java.util.List;
import java.util.Locale;

import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.URIResolver;
import javax.xml.transform.dom.DOMResult;
import javax.xml.transform.dom.DOMSource;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Document;
import org.xml.sax.SAXException;

import com.helger.annotation.Nonempty;
import com.helger.base.id.IHasID;
import com.helger.base.lang.EnumHelper;
import com.helger.io.resource.ClassPathResource;
import com.helger.io.resource.IReadableResource;
import com.helger.io.resource.URLResource;
import com.helger.phosit.validator.core.xml.XMLSecurity;
import com.helger.schematron.saxon.SchematronTransformerFactory;
import com.helger.schematron.sch.SchematronProviderXSLTFromSCH;
import com.helger.schematron.sch.SchematronSCHConfig;
import com.helger.schematron.schxslt.xslt2.SchematronProviderXSLTFromSchXslt_XSLT2;
import com.helger.schematron.schxslt.xslt2.SchematronSchXslt_XSLT2Config;
import com.helger.schematron.schxslt2.xslt.SchematronProviderXSLTFromSchXslt2;
import com.helger.schematron.schxslt2.xslt.SchematronSchXslt2Config;
import com.helger.xml.XMLFactory;
import com.helger.xml.transform.TransformSourceFactory;

/**
 * The Schematron processors a scenario can name in <code>validateWithSchematron/@compiler</code>.
 *
 * @author Philip Helger
 */
public enum ESchematronCompiler implements IHasID <String>
{
  SCHXSLT ("schxslt", "SchXslt1"),
  SCHXSLT2 ("schxslt2", "SchXslt2"),
  ISO_SCHEMATRON ("iso-schematron", "ISO Schematron");

  /** Used for rule sets that name no compiler */
  public static final ESchematronCompiler DEFAULT = SCHXSLT;

  private static final List <String> XSLT1_STEPS = List.of ("/xslt/1.0/include.xsl",
                                                            "/xslt/1.0/expand.xsl",
                                                            "/xslt/1.0/compile-for-svrl.xsl");

  private final String m_sID;
  private final String m_sDisplayName;

  ESchematronCompiler (@NonNull @Nonempty final String sID, @NonNull @Nonempty final String sDisplayName)
  {
    m_sID = sID;
    m_sDisplayName = sDisplayName;
  }

  public @NonNull @Nonempty String getID ()
  {
    return m_sID;
  }

  public @NonNull @Nonempty String getDisplayName ()
  {
    return m_sDisplayName;
  }

  /**
   * @param aSchematronURL
   *        the location of the Schematron
   * @param aURIResolver
   *        resolves the includes of the Schematron; <code>null</code> for the default, which blocks
   *        remote access
   * @return the XSLT producing SVRL
   * @throws IllegalStateException
   *         if the Schematron can not be read or its query binding is not supported by this
   *         compiler
   */
  public @NonNull Document transpile (@NonNull final URL aSchematronURL,
                                      @Nullable final URIResolver aURIResolver) throws TransformerException
  {
    final IReadableResource aResource = new URLResource (aSchematronURL);
    // The hardened parser first: no DTDs, hence no external entities, whichever transpiler reads
    // the file afterwards
    final Document aSchematron = _parse (aResource);
    return switch (this)
    {
      case SCHXSLT -> switch (_getQueryBinding (aSchematron))
      {
        // ph-schematron only wraps the XSLT 2 flavour of SchXslt
        case "", "xslt" -> _transpileXSLT1 (aSchematron, aSchematronURL.toExternalForm (), aURIResolver);
        case "xslt2", "xslt3" -> SchematronProviderXSLTFromSchXslt_XSLT2.createSchematronXSLT (SchematronSchXslt_XSLT2Config.builder (aResource)
                                                                                                                            .uriResolver (aURIResolver)
                                                                                                                            .build ());
        default -> throw new IllegalStateException ("Unsupported query language binding");
      };
      case SCHXSLT2 ->
      {
        if (!"xslt3".equals (_getQueryBinding (aSchematron)))
          throw new IllegalStateException ("SchXslt2 requires the query language binding 'xslt3'");
        yield SchematronProviderXSLTFromSchXslt2.createSchematronXSLT (SchematronSchXslt2Config.builder (aResource)
                                                                                               .uriResolver (aURIResolver)
                                                                                               .build ());
      }
      case ISO_SCHEMATRON -> SchematronProviderXSLTFromSCH.createSchematronXSLT (SchematronSCHConfig.builder (aResource)
                                                                                                    .uriResolver (aURIResolver)
                                                                                                    .build ());
    };
  }

  private static @NonNull Document _parse (@NonNull final IReadableResource aResource)
  {
    try (final InputStream aIS = aResource.getInputStream ())
    {
      if (aIS == null)
        throw new IllegalStateException ("No Schematron found for " + aResource.getPath ());
      return XMLSecurity.createDocumentBuilder ().parse (aIS, aResource.getAsURL ().toExternalForm ());
    }
    catch (final IOException | SAXException ex)
    {
      throw new IllegalStateException ("Failed to read the Schematron " + aResource.getPath (), ex);
    }
  }

  private static @NonNull String _getQueryBinding (@NonNull final Document aSchematron)
  {
    return aSchematron.getDocumentElement ().getAttribute ("queryBinding").toLowerCase (Locale.ROOT);
  }

  private static @NonNull Document _transpileXSLT1 (@NonNull final Document aSchematron,
                                                    @NonNull final String sSystemID,
                                                    @Nullable final URIResolver aURIResolver) throws TransformerException
  {
    Document ret = aSchematron;
    for (final String sStep : XSLT1_STEPS)
    {
      final Transformer aTransformer = SchematronTransformerFactory.getDefault ()
                                                                   .newTransformer (TransformSourceFactory.create (new ClassPathResource (sStep)));
      // Only the first step loads includes; the later ones refer to themselves with document ('')
      if (aURIResolver != null && ret == aSchematron)
        aTransformer.setURIResolver (aURIResolver);
      final DOMResult aResult = new DOMResult (XMLFactory.newDocument ());
      aTransformer.transform (new DOMSource (ret, sSystemID), aResult);
      ret = (Document) aResult.getNode ();
    }
    return ret;
  }

  /**
   * @throws IllegalArgumentException
   *         if there is no compiler with this ID
   */
  public static @NonNull ESchematronCompiler getFromIDOrThrow (@Nullable final String sID)
  {
    final ESchematronCompiler ret = EnumHelper.getFromIDOrNull (ESchematronCompiler.class, sID);
    if (ret == null)
      throw new IllegalArgumentException ("Unknown Schematron compiler: " + sID);
    return ret;
  }
}
