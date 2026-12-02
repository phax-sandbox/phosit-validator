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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.xml.XMLConstants;
import javax.xml.transform.dom.DOMSource;
import javax.xml.validation.Schema;
import javax.xml.validation.Validator;

import org.conformatron.api.model.action.CTStepResult;
import org.conformatron.api.model.detection.CTDetection;
import org.conformatron.api.model.detection.CTDetectionList;
import org.conformatron.api.model.detection.CTSeverity;
import org.conformatron.api.model.detection.CTStandardSeverity;
import org.conformatron.api.model.rule.CTApplyRulesResult;
import org.conformatron.api.model.rule.CTPreparedRuleSet;
import org.conformatron.api.model.source.CTParsedValidationSource;
import org.conformatron.api.model.source.CTReadResource;
import org.conformatron.api.model.validation.CTStandardValidationType;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

import com.helger.annotation.concurrent.Immutable;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.phosit.validator.core.model.ApplyRulesResult;
import com.helger.phosit.validator.core.model.Detection;
import com.helger.phosit.validator.core.model.DetectionList;
import com.helger.phosit.validator.core.model.DetectionLocation;
import com.helger.phosit.validator.core.model.PreparedRuleSet;
import com.helger.schematron.svrl.SVRLMarshaller;
import com.helger.schematron.svrl.jaxb.AssertionMessage;
import com.helger.schematron.svrl.jaxb.Dir;
import com.helger.schematron.svrl.jaxb.Emph;
import com.helger.schematron.svrl.jaxb.FailedAssert;
import com.helger.schematron.svrl.jaxb.SchematronOutputType;
import com.helger.schematron.svrl.jaxb.Span;
import com.helger.schematron.svrl.jaxb.SuccessfulReport;
import com.helger.schematron.svrl.jaxb.Text;

import net.sf.saxon.dom.NodeOverNodeInfo;
import net.sf.saxon.s9api.SaxonApiException;
import net.sf.saxon.s9api.XdmDestination;
import net.sf.saxon.s9api.XsltExecutable;
import net.sf.saxon.s9api.XsltTransformer;

/**
 * Step 7, apply-rules: applies every rule set to the document and applies the severity overrides of
 * the scenarios. Findings are a valid result; only an engine error fails the step, and the
 * remaining rule sets are skipped.
 *
 * @author Andreas Schmitz
 */
@Immutable
public final class StepApplyRules
{
  public static final String CODE_RULES_APPLIED = "rules-applied";
  public static final String CODE_SCHEMA_VIOLATION = "schema-violation";
  public static final String CODE_RULE_ENGINE_ERROR = "rule-engine-error";
  public static final String CODE_STEP_SKIPPED = "step-skipped";
  /** Code of a violated assertion without an ID */
  public static final String CODE_FAILED_ASSERT = "failed-assert";
  /** Code of a triggered report without an ID */
  public static final String CODE_SUCCESSFUL_REPORT = "successful-report";

  private static final Logger LOGGER = LoggerFactory.getLogger (StepApplyRules.class);

  private StepApplyRules ()
  {}

  public static @NonNull StepResult <CTApplyRulesResult> execute (@NonNull final CTParsedValidationSource aParsedSource,
                                                                  @NonNull final List <CTPreparedRuleSet> aRuleSets,
                                                                  @NonNull final Map <String, CTStandardSeverity> aOverrides)
  {
    final String sResourceID = aParsedSource.getSource ().getName ();
    final LinkedHashMap <CTPreparedRuleSet, CTDetectionList> aResults = new LinkedHashMap <> ();
    final ApplyRulesResult aResult = new ApplyRulesResult (aParsedSource, aResults);
    if (aRuleSets.isEmpty ())
      return new StepResult <> (CTStepResult.SKIPPED,
                                aResult,
                                DetectionList.of (Detection.info (CODE_STEP_SKIPPED,
                                                                  sResourceID,
                                                                  "No rule sets prepared (reason: no-rule-sets)")
                                                           .build ()));
    boolean bFailed = false;
    final ICommonsList <CTDetection> aAll = new CommonsArrayList <> ();
    for (final CTPreparedRuleSet aRuleSet : aRuleSets)
    {
      final String sHref = PreparedRuleSet.getHref (aRuleSet);
      List <CTDetection> aFindings;
      if (bFailed)
        aFindings = List.of (Detection.info (CODE_STEP_SKIPPED,
                                             sResourceID,
                                             "Rule set '" + sHref + "' skipped (reason: previous-execution-failed)")
                                      .build ());
      else
        try
        {
          final Object aCompilation = aRuleSet.getCompiledArtifact ().getCompilation ();
          final CTReadResource aDocument = aParsedSource.getSource ().getReadResource ();
          aFindings = aRuleSet.getEngineType () == CTStandardValidationType.XSD ? applySchema ((Schema) aCompilation,
                                                                                               aDocument)
                                                                                : applySchematron ((XsltExecutable) aCompilation,
                                                                                                   aDocument);
          // Overrides only ever touch the findings of the rules themselves
          aFindings = aFindings.stream ().map (x -> _override (x, aOverrides)).toList ();
          if (aFindings.isEmpty ())
            aFindings = List.of (Detection.info (CODE_RULES_APPLIED,
                                                 sResourceID,
                                                 "Rule set '" + sHref + "' applied without findings").build ());
        }
        catch (final SaxonApiException | IOException | RuntimeException ex)
        {
          LOGGER.error ("Rule engine error applying " + sHref, ex);
          bFailed = true;
          aFindings = List.of (Detection.error (CODE_RULE_ENGINE_ERROR,
                                                sResourceID,
                                                "Rule set '" + sHref + "' could not be applied: " + ex.getMessage ())
                                        .exception (ex)
                                        .build ());
        }
      aResults.put (aRuleSet, new DetectionList (aFindings));
      aAll.addAll (aFindings);
    }
    return new StepResult <> (bFailed ? CTStepResult.FAILURE : CTStepResult.SUCCESS, aResult, new DetectionList (aAll));
  }

  private static @NonNull CTDetection _override (@NonNull final CTDetection aDetection,
                                                 @NonNull final Map <String, CTStandardSeverity> aOverrides)
  {
    final String sCode = aDetection.getCode ();
    final CTSeverity aSeverity = sCode == null ? null : aOverrides.get (sCode);
    if (aSeverity == null || aSeverity == aDetection.getSeverity ())
      return aDetection;
    return ((Detection) aDetection).withSeverity (aSeverity);
  }

  /** @return The findings of a Schematron XSLT, in SVRL order. */
  public static @NonNull ICommonsList <CTDetection> applySchematron (@NonNull final XsltExecutable aExecutable,
                                                                     @NonNull final CTReadResource aDocument) throws SaxonApiException, IOException
  {
    final String sResourceID = aDocument.getName ();
    final XsltTransformer aTransformer = aExecutable.load ();
    final XdmDestination aDestination = new XdmDestination ();
    aTransformer.setDestination (aDestination);
    aTransformer.setSource (aDocument.getAsSource (sResourceID));
    aTransformer.transform ();

    final SVRLMarshaller aMarshaller = new SVRLMarshaller ();
    // Older Schematron processors do not create schema valid SVRL
    aMarshaller.setUseSchema (false);
    final SchematronOutputType aSVRL = aMarshaller.read (new DOMSource (NodeOverNodeInfo.wrap (aDestination.getXdmNode ()
                                                                                                           .getUnderlyingNode ())
                                                                                        .getOwnerDocument ()));
    if (aSVRL == null)
      throw new IllegalStateException ("The result of the transformation is no SVRL document");

    final ICommonsList <CTDetection> ret = new CommonsArrayList <> ();
    for (final Object aEntry : aSVRL.getActivePatternOrActiveGroupAndFiredRule ())
      if (aEntry instanceof final FailedAssert aFailed)
        ret.add (_toDetection (aFailed, CODE_FAILED_ASSERT, sResourceID));
      else
        if (aEntry instanceof final SuccessfulReport aReport)
          ret.add (_toDetection (aReport, CODE_SUCCESSFUL_REPORT, sResourceID));
    return ret;
  }

  // @role takes precedence over @flag; an unclassified finding is an error
  private static @NonNull CTStandardSeverity _severity (@Nullable final String sRole,
                                                        @NonNull final List <String> aFlags)
  {
    final String sLevel = sRole != null && !sRole.isBlank () ? sRole : aFlags.isEmpty () ? null : aFlags.get (0);
    if (sLevel == null)
      return CTStandardSeverity.ERROR;
    return switch (sLevel.toLowerCase (Locale.ROOT))
    {
      case "information", "info" -> CTStandardSeverity.NONE;
      case "warning", "warn" -> CTStandardSeverity.WARNING;
      default -> CTStandardSeverity.ERROR;
    };
  }

  private static @NonNull CTDetection _toDetection (@NonNull final AssertionMessage aMessage,
                                                    @NonNull final String sFallbackCode,
                                                    @NonNull final String sResourceID)
  {
    final Text aText = aMessage.getText ();
    final StringBuilder aSB = new StringBuilder ();
    if (aText != null)
      for (final Object aContent : aText.getContent ())
        aSB.append (_textOf (aContent).trim ());
    final String sID = aMessage.getId ();
    return Detection.builder (_severity (aMessage.getRole (), aMessage.getFlag ()),
                              sID == null || sID.isBlank () ? sFallbackCode : sID,
                              DetectionLocation.ofXPath (sResourceID, aMessage.getLocation ()),
                              aSB.toString ()).build ();
  }

  private static @NonNull String _textOf (@NonNull final Object aContent)
  {
    return switch (aContent)
    {
      case final Emph x -> x.getContent ();
      case final Span x -> x.getContent ();
      case final Dir x -> x.getContent ();
      default -> String.valueOf (aContent);
    };
  }

  /** @return The violations of the XML Schema, with line and column. */
  public static @NonNull ICommonsList <CTDetection> applySchema (@NonNull final Schema aSchema,
                                                                 @NonNull final CTReadResource aDocument) throws IOException
  {
    final String sResourceID = aDocument.getName ();
    final ICommonsList <CTDetection> ret = new CommonsArrayList <> ();
    final Validator aValidator = aSchema.newValidator ();
    try
    {
      aValidator.setProperty (XMLConstants.ACCESS_EXTERNAL_DTD, "");
      aValidator.setProperty (XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
    }
    catch (final SAXException ex)
    {
      LOGGER.warn ("Validator implementation does not support secure processing properties", ex);
    }
    aValidator.setErrorHandler (new ErrorHandler ()
    {
      private void _add (@NonNull final CTStandardSeverity eSeverity, @NonNull final SAXParseException ex)
      {
        ret.add (Detection.builder (eSeverity,
                                    CODE_SCHEMA_VIOLATION,
                                    DetectionLocation.of (sResourceID, ex),
                                    ex.getMessage ()).exception (ex).build ());
      }

      public void warning (final SAXParseException ex)
      {
        _add (CTStandardSeverity.WARNING, ex);
      }

      public void error (final SAXParseException ex)
      {
        _add (CTStandardSeverity.ERROR, ex);
      }

      public void fatalError (final SAXParseException ex)
      {
        _add (CTStandardSeverity.ERROR, ex);
      }
    });
    try
    {
      aValidator.validate (aDocument.getAsSource (sResourceID));
    }
    catch (final SAXException ex)
    {
      // A fatal violation aborts the validation; it was already collected
      if (ret.isEmpty ())
        throw new IllegalStateException ("Schema validation aborted: " + ex.getMessage (), ex);
    }
    return ret;
  }
}
