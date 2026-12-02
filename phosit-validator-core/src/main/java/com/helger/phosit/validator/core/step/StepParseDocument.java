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
package com.helger.phosit.validator.core.step;

import java.io.IOException;
import java.util.HexFormat;

import javax.xml.parsers.DocumentBuilder;

import org.conformatron.api.model.action.CTStepResult;
import org.conformatron.api.model.detection.CTDetection;
import org.conformatron.api.model.detection.CTStandardSeverity;
import org.conformatron.api.model.source.CTReadResource;
import org.jspecify.annotations.NonNull;
import org.w3c.dom.Document;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.phosit.validator.core.model.Detection;
import com.helger.phosit.validator.core.model.DetectionList;
import com.helger.phosit.validator.core.model.DetectionLocation;
import com.helger.phosit.validator.core.model.ParsedXmlSource;
import com.helger.phosit.validator.core.xml.XMLSecurity;

/**
 * Step 2, parse-document: checks well-formedness and creates the DOM.
 *
 * @author Andreas Schmitz
 * @author Philip Helger
 */
@Immutable
public final class StepParseDocument
{
  public static final String CODE_DOCUMENT_PARSED = "document-parsed";
  public static final String CODE_NOT_WELLFORMED = "not-wellformed";
  public static final String CODE_SOURCE_READ_ERROR = "source-read-error";

  private StepParseDocument ()
  {}

  private static @NonNull Detection _notWellformed (@NonNull final String sResourceID,
                                                    @NonNull final SAXParseException ex)
  {
    return Detection.builder (CTStandardSeverity.ERROR,
                              CODE_NOT_WELLFORMED,
                              DetectionLocation.of (sResourceID, ex),
                              ex.getMessage ()).exception (ex).build ();
  }

  public static @NonNull StepResult <ParsedXmlSource> execute (@NonNull final CTReadResource aInput)
  {
    ValueEnforcer.notNull (aInput, "Input");
    final String sResourceID = aInput.getName ();
    final ICommonsList <CTDetection> aErrors = new CommonsArrayList <> ();
    try
    {
      final DocumentBuilder aBuilder = XMLSecurity.createDocumentBuilder ();
      aBuilder.setErrorHandler (new ErrorHandler ()
      {
        public void warning (final SAXParseException ex)
        {
          // Warnings do not affect well-formedness
        }

        public void error (final SAXParseException ex)
        {
          aErrors.add (_notWellformed (sResourceID, ex));
        }

        public void fatalError (final SAXParseException ex) throws SAXException
        {
          error (ex);
          throw ex;
        }
      });
      final InputSource aSource = new InputSource (aInput.getSourceStream ());
      aSource.setSystemId (sResourceID);
      final Document aDocument = aBuilder.parse (aSource);
      if (aErrors.isEmpty ())
      {
        final String sHash = aInput.getHashAlgorithmName () + "=" + HexFormat.of ().formatHex (aInput.getHashBytes ());
        return new StepResult <> (CTStepResult.SUCCESS,
                                  new ParsedXmlSource (aInput, aDocument),
                                  DetectionList.of (Detection.info (CODE_DOCUMENT_PARSED, sResourceID, sHash)
                                                             .build ()));
      }
    }
    catch (final SAXParseException ex)
    {
      // Usually already collected by the error handler
      if (aErrors.containsNone (x -> x.getLinkedException () == ex))
        aErrors.add (_notWellformed (sResourceID, ex));
    }
    catch (final SAXException ex)
    {
      aErrors.add (Detection.error (CODE_NOT_WELLFORMED, sResourceID, ex.getMessage ()).exception (ex).build ());
    }
    catch (final IOException ex)
    {
      aErrors.add (Detection.error (CODE_SOURCE_READ_ERROR, sResourceID, ex.getMessage ()).exception (ex).build ());
    }
    // The resource still identifies the document in the partial report
    return new StepResult <> (CTStepResult.FAILURE, new ParsedXmlSource (aInput, null), new DetectionList (aErrors));
  }
}
