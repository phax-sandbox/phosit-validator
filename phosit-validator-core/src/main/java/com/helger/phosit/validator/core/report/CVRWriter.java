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
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import javax.xml.XMLConstants;
import javax.xml.namespace.QName;

import org.conformatron.api.model.action.CTActionType;
import org.conformatron.api.model.detection.CTDetection;
import org.conformatron.api.model.detection.CTDetectionList;
import org.conformatron.api.model.detection.CTSeverity;
import org.conformatron.api.model.detection.CTStandardSeverity;
import org.conformatron.api.model.rule.CTPreparedRuleSet;
import org.conformatron.api.model.validation.CTStandardValidationType;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.collection.commons.CommonsLinkedHashSet;
import com.helger.collection.commons.ICommonsOrderedSet;
import com.helger.datetime.xml.XMLOffsetDateTime;
import com.helger.phosit.validator.core.ValidationResult;
import com.helger.phosit.validator.core.model.Detection;
import com.helger.phosit.validator.core.model.DetectionLocation;
import com.helger.phosit.validator.core.model.ParsedXmlSource;
import com.helger.phosit.validator.core.model.PreparedRuleSet;
import com.helger.phosit.validator.core.model.ReadResource;
import com.helger.phosit.validator.core.step.StepApplyRules;
import com.helger.phosit.validator.core.step.StepDecision;
import com.helger.phosit.validator.core.step.StepParseDocument;
import com.helger.phosit.validator.core.step.StepResult;
import com.helger.phosit.validator.core.xml.XMLSecurity;
import com.helger.phosit.validator.xvrl.CXVRL;
import com.helger.phosit.validator.xvrl.XVRLMarshaller;
import com.helger.phosit.validator.xvrl.jaxb.ObjectFactory;
import com.helger.phosit.validator.xvrl.jaxb.XvrlContextType;
import com.helger.phosit.validator.xvrl.jaxb.XvrlCreatorType;
import com.helger.phosit.validator.xvrl.jaxb.XvrlDetectionType;
import com.helger.phosit.validator.xvrl.jaxb.XvrlDigestType;
import com.helger.phosit.validator.xvrl.jaxb.XvrlDocumentType;
import com.helger.phosit.validator.xvrl.jaxb.XvrlLocationType;
import com.helger.phosit.validator.xvrl.jaxb.XvrlMessageType;
import com.helger.phosit.validator.xvrl.jaxb.XvrlMetadataType;
import com.helger.phosit.validator.xvrl.jaxb.XvrlReportType;
import com.helger.phosit.validator.xvrl.jaxb.XvrlReportsType;
import com.helger.phosit.validator.xvrl.jaxb.XvrlSchemaType;
import com.helger.phosit.validator.xvrl.jaxb.XvrlSeverityType;
import com.helger.phosit.validator.xvrl.jaxb.XvrlSupplementalType;
import com.helger.phosit.validator.xvrl.jaxb.XvrlTimestampType;
import com.helger.phosit.validator.xvrl.jaxb.XvrlValidatorType;
import com.helger.phosit.validator.xvrl.jaxb.XvrlValidityType;
import com.helger.phosit.validator.xvrl.jaxb.XvrlWorstType;
import com.helger.schematron.CSchematron;
import com.helger.xml.namespace.MapBasedNamespaceContext;

/**
 * Writes a validation run as CVR, the Conformance Validation Report, a profile of XVRL.
 * <ul>
 * <li>One report per executed step, apply-rules one per rule set.</li>
 * <li>The digest omits what says nothing: zero counts, and the worst severity while everything is
 * valid or there is a single detection.</li>
 * <li>Severity and code only appear on errors, warnings and rule findings.</li>
 * <li>What a detection is about goes into <code>context</code>; the document hash and the parsed
 * document travel with the parse step, the applied scenario with the selection step.</li>
 * <li>A UTF-8 document is embedded as XML, any other one base64 encoded.</li>
 * </ul>
 *
 * @author Andreas Schmitz
 */
@Immutable
public class CVRWriter
{
  /** <code>xml:id</code> of the message carrying the source document */
  public static final String ID_DOCUMENT_CONTENT = "parse-document-content";
  /** <code>xml:id</code> of the message carrying the selected scenario */
  public static final String ID_SCENARIO_CONTENT = "select-scenario-content";
  public static final String ENCODING_DOM = "dom";
  public static final String ENCODING_BASE64 = "base64";
  /** <code>role</code> of the supplemental carrying a Java stack trace */
  public static final String ROLE_JAVA_TRACE = "java-trace";

  private static final String XSLT_PROCESSOR_NAME = "Saxon";
  private static final Logger LOGGER = LoggerFactory.getLogger (CVRWriter.class);

  private final String m_sValidatorName;
  private final String m_sValidatorVersion;

  public CVRWriter (@NonNull @Nonempty final String sValidatorName, @NonNull @Nonempty final String sValidatorVersion)
  {
    ValueEnforcer.notEmpty (sValidatorName, "ValidatorName");
    ValueEnforcer.notEmpty (sValidatorVersion, "ValidatorVersion");
    m_sValidatorName = sValidatorName;
    m_sValidatorVersion = sValidatorVersion;
  }

  public @NonNull String getValidatorName ()
  {
    return m_sValidatorName;
  }

  public @NonNull String getValidatorVersion ()
  {
    return m_sValidatorVersion;
  }

  /** Write the report formatted in UTF-8; the stream is not closed. */
  public void write (@NonNull final ValidationResult aResult, @NonNull final OutputStream aOS) throws IOException
  {
    final XVRLMarshaller aMarshaller = new XVRLMarshaller ();
    aMarshaller.setNamespaceContext (new MapBasedNamespaceContext ().setDefaultNamespaceURI (CXVRL.NAMESPACE_URI)
                                                                    .addMapping ("cvr", CVRProfile.NAMESPACE_URI));
    // Schema problems are logged but do not suppress the report: several unconditional scenarios
    // repeat an xml:id
    aMarshaller.setValidationEventHandler (x -> {
      LOGGER.warn ("CVR: " + x.getMessage ());
      return true;
    });
    final byte [] aBytes = aMarshaller.getAsBytes (build (aResult));
    if (aBytes == null)
      throw new IOException ("Failed to write the CVR of " + aResult.getDocumentName ());
    aOS.write (aBytes);
  }

  /** @return The report object model. */
  public @NonNull XvrlReportsType build (@NonNull final ValidationResult aResult)
  {
    final XvrlReportsType ret = new XvrlReportsType ();
    ret.getOtherAttributes ().put (_cvr ("conformant"), Boolean.toString (aResult.isConformant ()));
    ret.getOtherAttributes ().put (_cvr ("status"), aResult.isCompleted () ? "COMPLETED" : "CANCELLED");

    final XvrlMetadataType aMetadata = new XvrlMetadataType ();
    aMetadata.addTimestampOrValidatorOrCreator (_now ());
    aMetadata.addTimestampOrValidatorOrCreator (_validator (m_sValidatorName, m_sValidatorVersion));
    final XvrlDocumentType aDocument = new XvrlDocumentType ();
    aDocument.setHref (aResult.getDocumentName ());
    aMetadata.addTimestampOrValidatorOrCreator (aDocument);
    ret.setMetadata (aMetadata);

    _addStep (ret, CTActionType.PARSE_DOCUMENT, aResult.getParse (), aResult.getParse ().value ());
    _addStep (ret, CTActionType.DETECT_SCENARIOS, aResult.getDetect (), null);
    _addStep (ret, CTActionType.SELECT_SCENARIO, aResult.getSelect (), null);
    _addStep (ret, CTActionType.RETRIEVE_ARTIFACTS, aResult.getRetrieve (), null);
    if (aResult.getPrepare () != null)
      ret.addReportOrReportsOrDigest (_report (CTActionType.PREPARE_RULES,
                                               CTActionType.PREPARE_RULES.getName (),
                                               aResult.getPrepare ().detections (),
                                               null,
                                               aResult.getPrepare ().value (),
                                               null));
    if (aResult.getApply () != null)
      aResult.getApply ()
             .value ()
             .getResultsByRuleSet ()
             .forEach ( (aRuleSet, aDetections) -> ret.addReportOrReportsOrDigest (_report (CTActionType.APPLY_RULES,
                                                                                            CTActionType.APPLY_RULES.getName (),
                                                                                            aDetections,
                                                                                            aRuleSet,
                                                                                            null,
                                                                                            null)));
    _addStep (ret, CTActionType.COMPUTE_CONFORMANCE, aResult.getConformance (), null);
    ret.addReportOrReportsOrDigest (_report (null,
                                             StepDecision.STEP_NAME,
                                             aResult.getDecisionStep ().detections (),
                                             null,
                                             null,
                                             null));
    return ret;
  }

  private void _addStep (@NonNull final XvrlReportsType aReports,
                         @NonNull final CTActionType eStep,
                         @Nullable final StepResult <?> aStep,
                         @Nullable final ParsedXmlSource aParsed)
  {
    if (aStep != null)
      aReports.addReportOrReportsOrDigest (_report (eStep, eStep.getName (), aStep.detections (), null, null, aParsed));
  }

  private @NonNull XvrlReportType _report (@Nullable final CTActionType eStep,
                                           @NonNull final String sStepName,
                                           @NonNull final CTDetectionList aDetections,
                                           @Nullable final CTPreparedRuleSet aRuleSet,
                                           @Nullable final List <CTPreparedRuleSet> aPrepared,
                                           @Nullable final ParsedXmlSource aParsed)
  {
    final XvrlMetadataType aMetadata = new XvrlMetadataType ();
    aMetadata.addTimestampOrValidatorOrCreator (_now ());
    if (aPrepared != null)
    {
      // Which engine compiled the rules is a property of this step
      aPrepared.stream ()
               .map (x -> x instanceof final PreparedRuleSet aImpl ? aImpl.getTranspilerID () : null)
               .filter (Objects::nonNull)
               .distinct ()
               .forEach (x -> aMetadata.addTimestampOrValidatorOrCreator (_validator (x, null)));
      aPrepared.stream ()
               .map (CTPreparedRuleSet::getEngineVersion)
               .filter (Objects::nonNull)
               .distinct ()
               .forEach (x -> aMetadata.addTimestampOrValidatorOrCreator (_validator (XSLT_PROCESSOR_NAME, x)));
    }
    final XvrlCreatorType aCreator = new XvrlCreatorType ();
    aCreator.setName (sStepName);
    aMetadata.addTimestampOrValidatorOrCreator (aCreator);
    if (aRuleSet != null)
    {
      final XvrlSchemaType aSchema = new XvrlSchemaType ();
      aSchema.setHref (PreparedRuleSet.getHref (aRuleSet));
      aSchema.setSchematypens (aRuleSet.getEngineType () == CTStandardValidationType.XSD ? XMLConstants.W3C_XML_SCHEMA_NS_URI
                                                                                         : CSchematron.NAMESPACE_SCHEMATRON);
      if (aRuleSet.getPhase () != null)
        aSchema.getOtherAttributes ().put (_cvr ("phase"), aRuleSet.getPhase ());
      aMetadata.addTimestampOrValidatorOrCreator (aSchema);
    }

    final XvrlReportType ret = new XvrlReportType ();
    ret.setMetadata (aMetadata);
    for (final CTDetection aDetection : aDetections.getAll ())
      ret.addDetection (_detection (eStep, (Detection) aDetection, aParsed));
    ret.setDigest (_digest (aDetections));
    return ret;
  }

  private static @NonNull XvrlDigestType _digest (@NonNull final CTDetectionList aDetections)
  {
    final XvrlDigestType ret = new XvrlDigestType ();
    final boolean bValid = !aDetections.containsAtLeastOneError ();
    ret.setValid (XvrlValidityType.fromValue (Boolean.toString (bValid)));
    if (!bValid && aDetections.getCount () > 1)
      ret.setWorst (XvrlWorstType.fromValue (_severity (aDetections.getWorstSeverity ()).value ()));
    final int nErrors = aDetections.getErrorCount ();
    if (nErrors > 0)
      ret.setErrorCount (BigInteger.valueOf (nErrors));
    final int nWarnings = aDetections.getWarningCount ();
    if (nWarnings > 0)
      ret.setWarningCount (BigInteger.valueOf (nWarnings));
    final ICommonsOrderedSet <String> aCodes = new CommonsLinkedHashSet <> ();
    aDetections.getAllErrors ().forEach (x -> aCodes.addIfNotNull (x.getCode ()));
    // An empty list would be written as an empty attribute
    if (aCodes.isNotEmpty ())
      ret.getErrorCodes ().addAll (aCodes);
    return ret;
  }

  private @NonNull XvrlDetectionType _detection (@Nullable final CTActionType eStep,
                                                 @NonNull final Detection aDetection,
                                                 @Nullable final ParsedXmlSource aParsed)
  {
    final XvrlDetectionType ret = new XvrlDetectionType ();
    final CTSeverity aSeverity = aDetection.getSeverity ();
    // A code on a mere step status statement would suggest a finding where there is none
    final String sCode = aDetection.getCode ();
    if (aSeverity.isError () ||
        aSeverity.isWarning () ||
        (eStep == CTActionType.APPLY_RULES &&
         !StepApplyRules.CODE_RULES_APPLIED.equals (sCode) &&
         !StepApplyRules.CODE_STEP_SKIPPED.equals (sCode)))
    {
      ret.setSeverity (_severity (aSeverity));
      ret.setCode (sCode);
    }
    if (aDetection.getOriginalSeverity () != null)
      ret.getOtherAttributes ()
         .put (_cvr ("original-severity"), _severity (aDetection.getOriginalSeverity ()).value ());
    aDetection.getAttributes ().forEach ( (k, v) -> ret.getOtherAttributes ().put (_cvr (k), v));

    final boolean bDocument = aParsed != null && StepParseDocument.CODE_DOCUMENT_PARSED.equals (sCode);
    if (bDocument)
      ret.addLocationOrProvenanceOrTitle (_documentMessage (aParsed));
    else
    {
      final XvrlMessageType aMessage = new XvrlMessageType ();
      aMessage.addContent (aDetection.getText ().getDisplayTextLocaleIndependent ());
      ret.addLocationOrProvenanceOrTitle (aMessage);
      if (aDetection.getEmbeddedXML () != null)
        ret.addLocationOrProvenanceOrTitle (_scenarioMessage (aDetection.getEmbeddedXML ()));
    }
    if (aDetection.getLinkedException () != null)
    {
      final StringWriter aTrace = new StringWriter ();
      aDetection.getLinkedException ().printStackTrace (new PrintWriter (aTrace, true));
      final XvrlSupplementalType aSupplemental = new XvrlSupplementalType ();
      aSupplemental.setRole (ROLE_JAVA_TRACE);
      aSupplemental.addContent (aTrace.toString ());
      ret.addLocationOrProvenanceOrTitle (aSupplemental);
    }

    final DetectionLocation aLocation = aDetection.getLocation ();
    final String sHash = bDocument ? HexFormat.of ().formatHex (aParsed.resource ().getHashBytes ())
                                   : aDetection.getHash ();
    if (aLocation.isPositional () || sHash != null)
    {
      final XvrlContextType aContext = new XvrlContextType ();
      if (aLocation.isPositional ())
        aContext.addContent (new ObjectFactory ().createLocation (_location (aLocation,
                                                                             aDetection.getLocationAttributes ())));
      if (sHash != null)
        aContext.addContent (_hashElement (bDocument ? aParsed.resource ().getHashAlgorithmName ()
                                                     : ReadResource.HASH_ALGORITHM_NAME, sHash));
      ret.addLocationOrProvenanceOrTitle (aContext);
    }
    return ret;
  }

  private static @NonNull XvrlLocationType _location (@NonNull final DetectionLocation aSrc,
                                                      @NonNull final Map <String, String> aAttributes)
  {
    final XvrlLocationType ret = new XvrlLocationType ();
    ret.setXpath (aSrc.xpath ());
    ret.setHref (aSrc.href ());
    if (aSrc.hasLineNumber ())
      ret.setLine (BigInteger.valueOf (aSrc.getLineNumber ()));
    if (aSrc.hasColumnNumber ())
      ret.setColumn (BigInteger.valueOf (aSrc.getColumnNumber ()));
    aAttributes.forEach ( (k, v) -> ret.getOtherAttributes ().put (_cvr (k), v));
    return ret;
  }

  private static @NonNull Element _hashElement (@NonNull final String sAlgorithm, @NonNull final String sValue)
  {
    final Element ret = XMLSecurity.createDocumentBuilder ()
                                   .newDocument ()
                                   .createElementNS (CVRProfile.NAMESPACE_URI, "cvr:hash");
    ret.setAttributeNS (CVRProfile.NAMESPACE_URI, "cvr:algorithm", sAlgorithm);
    ret.setTextContent (sValue);
    return ret;
  }

  private static @NonNull XvrlMessageType _xmlMessage (@NonNull final String sID,
                                                       @NonNull final String sMimeType,
                                                       @NonNull final String sEncoding)
  {
    final XvrlMessageType ret = new XvrlMessageType ();
    ret.setId (sID);
    ret.getOtherAttributes ().put (_cvr ("mime-type"), sMimeType);
    ret.getOtherAttributes ().put (_cvr ("encoding"), sEncoding);
    return ret;
  }

  private static @NonNull XvrlMessageType _documentMessage (@NonNull final ParsedXmlSource aParsed)
  {
    // The payload is only ever written for a successfully parsed document
    final Document aDOM = aParsed.document ();
    String sSourceEncoding = aDOM.getXmlEncoding () != null ? aDOM.getXmlEncoding () : aDOM.getInputEncoding ();
    if (sSourceEncoding == null)
      sSourceEncoding = StandardCharsets.UTF_8.name ();
    final boolean bAsDOM = StandardCharsets.UTF_8.name ().equalsIgnoreCase (sSourceEncoding);
    final XvrlMessageType ret = _xmlMessage (ID_DOCUMENT_CONTENT,
                                             "application/xml",
                                             bAsDOM ? ENCODING_DOM : ENCODING_BASE64);
    if (bAsDOM)
      ret.addContent (aDOM.getDocumentElement ());
    else
    {
      // Byte faithful, as writing the fragment into the report would transcode it
      ret.getOtherAttributes ().put (_cvr ("source-encoding"), sSourceEncoding);
      try (final InputStream aIS = aParsed.resource ().getSourceStream ())
      {
        ret.addContent (Base64.getEncoder ().encodeToString (aIS.readAllBytes ()));
      }
      catch (final IOException ex)
      {
        throw new UncheckedIOException (ex);
      }
    }
    return ret;
  }

  private static @NonNull XvrlMessageType _scenarioMessage (final byte @NonNull [] aXML)
  {
    final XvrlMessageType ret = _xmlMessage (ID_SCENARIO_CONTENT, "application/xml", ENCODING_DOM);
    try
    {
      ret.addContent (XMLSecurity.createDocumentBuilder ()
                                 .parse (new NonBlockingByteArrayInputStream (aXML))
                                 .getDocumentElement ());
    }
    catch (final SAXException | IOException ex)
    {
      throw new IllegalStateException ("Embedded XML is not well-formed", ex);
    }
    return ret;
  }

  private static @NonNull XvrlValidatorType _validator (@NonNull final String sName, @Nullable final String sVersion)
  {
    final XvrlValidatorType ret = new XvrlValidatorType ();
    ret.setName (sName);
    ret.setVersion (sVersion);
    return ret;
  }

  private static @NonNull XvrlTimestampType _now ()
  {
    final XvrlTimestampType ret = new XvrlTimestampType ();
    ret.setValue (XMLOffsetDateTime.of (OffsetDateTime.now ().truncatedTo (ChronoUnit.SECONDS)));
    return ret;
  }

  private static @NonNull XvrlSeverityType _severity (@NonNull final CTSeverity aSeverity)
  {
    // A downgraded rule finding is an information, not an unspecified severity
    return XvrlSeverityType.fromValue (aSeverity == CTStandardSeverity.ERROR ? "error"
                                                                             : aSeverity == CTStandardSeverity.WARNING ? "warning"
                                                                                                                       : aSeverity == CTStandardSeverity.NONE ? "info"
                                                                                                                                                              : "unspecified");
  }

  private static @NonNull QName _cvr (@NonNull final String sLocalName)
  {
    return new QName (CVRProfile.NAMESPACE_URI, sLocalName, "cvr");
  }
}
