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
package com.helger.phosit.validator.core.report;

import java.io.IOException;
import java.io.UncheckedIOException;

import javax.xml.transform.TransformerException;
import javax.xml.transform.dom.DOMSource;
import javax.xml.validation.Schema;

import org.conformatron.api.model.detection.CTDetection;
import org.conformatron.api.model.detection.CTDetectionList;
import org.conformatron.api.model.source.CTReadResource;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.concurrent.Immutable;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.io.resource.ClassPathResource;
import com.helger.io.resource.IReadableResource;
import com.helger.phosit.validator.core.model.Detection;
import com.helger.phosit.validator.core.model.DetectionList;
import com.helger.phosit.validator.core.repo.ESchematronCompiler;
import com.helger.phosit.validator.core.step.StepApplyRules;
import com.helger.phosit.validator.core.step.StepParseDocument;
import com.helger.phosit.validator.core.xml.XMLSecurity;
import com.helger.phosit.validator.xvrl.CXVRL;
import com.helger.xml.schema.XMLSchemaCache;

import net.sf.saxon.s9api.SaxonApiException;
import net.sf.saxon.s9api.XsltExecutable;

/**
 * CVR, the Conformance Validation Report, is the XVRL profile of the validator. A report is checked
 * against the XVRL XML Schema and then against the profile Schematron.
 *
 * @author Andreas Schmitz
 */
@Immutable
public final class CVRProfile
{
  public static final String NAMESPACE_URI = "urn:conformatron:cvr:draft";
  /** Types the CVR extension vocabulary */
  public static final ClassPathResource XSD = new ClassPathResource ("/schemas/cvr.xsd",
                                                                     CVRProfile.class.getClassLoader ());
  /** The profile constraints */
  public static final ClassPathResource SCHEMATRON = new ClassPathResource ("/schematron/cvr.sch",
                                                                            CVRProfile.class.getClassLoader ());

  private static final Logger LOGGER = LoggerFactory.getLogger (CVRProfile.class);

  /**
   * The outcome of a check. A check stops at the first stage with errors.
   *
   * @param parse
   *        well-formedness errors
   * @param schema
   *        XML Schema violations, <code>null</code> if not checked
   * @param schematron
   *        profile violations, <code>null</code> if not checked
   */
  public record Result (@NonNull CTDetectionList parse,
                        @Nullable CTDetectionList schema,
                        @Nullable CTDetectionList schematron)
  {
    public boolean containsNoError ()
    {
      return parse.containsNoError () &&
             (schema == null || schema.containsNoError ()) &&
             (schematron == null || schematron.containsNoError ());
    }
  }

  // Transpiled on first use
  private static final class SchematronHolder
  {
    static final XsltExecutable EXECUTABLE;

    static
    {
      try
      {
        EXECUTABLE = XMLSecurity.getProcessor ()
                                .newXsltCompiler ()
                                .compile (new DOMSource (ESchematronCompiler.SCHXSLT2.transpile (SCHEMATRON.getAsURL (),
                                                                                                 null)));
      }
      catch (final TransformerException | SaxonApiException ex)
      {
        throw new IllegalStateException ("Failed to compile the CVR profile Schematron", ex);
      }
    }
  }

  private CVRProfile ()
  {}

  // Each applied scenario is embedded with the same xml:id, so a run applying several scenarios repeats it. The report
  // is kept as the KoSIT validator writes it, and its check never complained about this.
  private static boolean _isRepeatedScenarioID (@NonNull final CTDetection aDetection)
  {
    final String sText = aDetection.getText ().getDisplayTextLocaleIndependent ();
    return (sText.startsWith ("cvc-id.2:") || sText.startsWith ("cvc-attribute.3:")) &&
           sText.contains ("'" + CVRWriter.ID_SCENARIO_CONTENT + "'");
  }

  /** @return The XML Schema of XVRL plus the CVR vocabulary. */
  public static @NonNull Schema getSchema ()
  {
    final ICommonsList <IReadableResource> aXSDs = new CommonsArrayList <> (CXVRL.getAllXSDs ());
    // CVR before XVRL
    aXSDs.add (1, XSD);
    return XMLSchemaCache.getInstance ().getSchema (aXSDs);
  }

  public static @NonNull Result validate (@NonNull final CTReadResource aReport)
  {
    final var aParsed = StepParseDocument.execute (aReport);
    if (!aParsed.isSuccess ())
      return new Result (aParsed.detections (), null, null);
    final CTDetectionList aNoParseErrors = DetectionList.of ();
    try
    {
      final CTDetectionList aSchema = new DetectionList (StepApplyRules.applySchema (getSchema (), aReport)
                                                                       .getAll (x -> !_isRepeatedScenarioID (x)));
      if (aSchema.containsAtLeastOneError ())
        return new Result (aNoParseErrors, aSchema, null);
      try
      {
        return new Result (aNoParseErrors,
                           aSchema,
                           new DetectionList (StepApplyRules.applySchematron (SchematronHolder.EXECUTABLE, aReport)));
      }
      catch (final SaxonApiException | RuntimeException ex)
      {
        // Not a statement about the report
        LOGGER.error ("Failed to apply the CVR profile Schematron to '" + aReport.getName () + "'", ex);
        return new Result (aNoParseErrors,
                           aSchema,
                           DetectionList.of (Detection.error (StepApplyRules.CODE_RULE_ENGINE_ERROR,
                                                              aReport.getName (),
                                                              "The CVR profile Schematron could not be applied: " +
                                                                                  ex.getMessage ())
                                                      .exception (ex)
                                                      .build ()));
      }
    }
    catch (final IOException ex)
    {
      throw new UncheckedIOException (ex);
    }
  }
}
