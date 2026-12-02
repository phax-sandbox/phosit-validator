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

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;

import org.conformatron.api.model.action.CTActionType;
import org.conformatron.api.model.conformance.CTComputeConformanceResult;
import org.conformatron.api.model.rule.CTApplyRulesResult;
import org.conformatron.api.model.rule.CTPreparedRuleSet;
import org.conformatron.api.model.validation.CTResolvedValidationArtifact;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import com.helger.collection.commons.ICommonsList;
import com.helger.phosit.validator.core.TestHelper;
import com.helger.phosit.validator.core.ValidationResult;
import com.helger.phosit.validator.core.config.ScenarioMatch;
import com.helger.phosit.validator.core.config.ScenarioSet;
import com.helger.phosit.validator.core.model.ConformanceTarget;
import com.helger.phosit.validator.core.model.ParsedXmlSource;
import com.helger.phosit.validator.core.repo.ArtifactResolver;
import com.helger.phosit.validator.core.step.StepApplyRules;
import com.helger.phosit.validator.core.step.StepComputeConformance;
import com.helger.phosit.validator.core.step.StepDecision;
import com.helger.phosit.validator.core.step.StepDetectScenarios;
import com.helger.phosit.validator.core.step.StepParseDocument;
import com.helger.phosit.validator.core.step.StepPrepareRules;
import com.helger.phosit.validator.core.step.StepResult;
import com.helger.phosit.validator.core.step.StepRetrieveArtifacts;
import com.helger.phosit.validator.core.step.StepSelectScenario;
import com.helger.phosit.validator.scenario.v2.Scenario2Marshaller;
import com.helger.phosit.validator.testdata.TestResources;
import com.helger.phosit.validator.xvrl.CXVRL;
import com.helger.schematron.CSchematron;

/**
 * Tests the {@link CVRWriter} draft format: a completed run serializes with one report per step
 * (and per rule set for APPLY_RULES), a cancelled run still serializes as partial CVR (ADR-004
 * constraint 2).
 */
public class CVRWriterTest
{

  private static final String NS = CXVRL.NAMESPACE_URI;

  private static final String NS_CVR = CVRProfile.NAMESPACE_URI;

  private ScenarioSet configuration;

  private final CVRWriter writer = new CVRWriter ("KoSIT XML Validator (canonical pipeline)", "2.0.0-SNAPSHOT");

  @BeforeEach
  public void setup ()
  {
    this.configuration = TestHelper.load (TestResources.Simple.SCENARIOS_WITH_SCH);
  }

  private ValidationResult runPipeline (final URI document)
  {
    final StepResult <ParsedXmlSource> parsed = StepParseDocument.execute (TestHelper.read (document));
    if (!parsed.isSuccess ())
    {
      return new ValidationResult (this.writer, parsed, null, null, null, null, null, null);
    }
    final StepResult <ICommonsList <ScenarioMatch>> detected = StepDetectScenarios.execute (this.configuration.scenarios (),
                                                                                            parsed.value (),
                                                                                            null);
    final StepResult <ICommonsList <ScenarioMatch>> selected = StepSelectScenario.execute (detected.value ());
    final StepResult <ICommonsList <CTResolvedValidationArtifact>> retrieved = StepRetrieveArtifacts.execute (new ArtifactResolver (TestResources.Simple.REPOSITORY_URI,
                                                                                                                                    true),
                                                                                                              selected.value ()
                                                                                                                      .get (0)
                                                                                                                      .getArtifactReferences (),
                                                                                                              selected.value ()
                                                                                                                      .get (0)
                                                                                                                      .getParsedSource ()
                                                                                                                      .getSource ()
                                                                                                                      .getName ());
    final StepResult <ICommonsList <CTPreparedRuleSet>> prepared = StepPrepareRules.execute (this.configuration.scenarios ()
                                                                                                               .get (0)
                                                                                                               .getRepository (),
                                                                                             retrieved.value (),
                                                                                             "test");
    final StepResult <CTApplyRulesResult> applied = StepApplyRules.execute (parsed.value (),
                                                                            prepared.value (),
                                                                            Map.of ());
    final StepResult <CTComputeConformanceResult> conformance = StepComputeConformance.execute (applied.value (),
                                                                                                List.of (ConformanceTarget.ofScenario (selected.value ()
                                                                                                                                               .get (0))));
    return new ValidationResult (this.writer, parsed, detected, selected, retrieved, prepared, applied, conformance);
  }

  private Document serialize (final URI document) throws Exception
  {
    final ByteArrayOutputStream out = new ByteArrayOutputStream ();
    this.writer.write (runPipeline (document), out);
    // CVR is a profile of XVRL: a report that does not validate against it is not a CVR report
    CVRAssert.assertValidCvr ("test-document.xml", out.toByteArray ());

    final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance ();
    factory.setNamespaceAware (true);
    factory.setFeature (XMLConstants.FEATURE_SECURE_PROCESSING, true);
    // well-formedness is the first assertion: parsing fails on broken output
    return factory.newDocumentBuilder ().parse (new ByteArrayInputStream (out.toByteArray ()));
  }

  private static List <Element> reports (final Document cvr)
  {
    final NodeList nodes = cvr.getElementsByTagNameNS (NS, "report");
    return IntStream.range (0, nodes.getLength ()).mapToObj (i -> (Element) nodes.item (i)).toList ();
  }

  private static String creator (final Element report)
  {
    return ((Element) report.getElementsByTagNameNS (NS, "creator").item (0)).getAttribute ("name");
  }

  @Test
  public void testCompletedRunSerializesOneReportPerStepExecution () throws Exception
  {
    final Document cvr = serialize (TestResources.Simple.SIMPLE_VALID);
    final Element root = cvr.getDocumentElement ();

    assertThat (root.getLocalName ()).isEqualTo ("reports");
    assertThat (root.getAttributeNS (NS_CVR, "conformant")).isEqualTo ("true");
    assertThat (root.getAttributeNS (NS_CVR, "status")).isEqualTo ("COMPLETED");
    // document by reference only — no checksum attributes in the root metadata
    final Element document = (Element) root.getElementsByTagNameNS (NS, "document").item (0);
    assertThat (document.getAttribute ("href")).endsWith ("simple.xml");
    assertThat (document.getAttributeNS (NS_CVR, "checksum")).isEmpty ();
    // the document hash is context of the detection, not one of its messages
    final Element parseReport = reports (cvr).get (0);
    final Element hash = (Element) parseReport.getElementsByTagNameNS (NS_CVR, "hash").item (0);
    assertThat (hash.getAttributeNS (NS_CVR, "algorithm")).isEqualTo ("SHA-512");
    assertThat (hash.getTextContent ()).matches ("[0-9a-f]{128}");
    assertThat (parseReport.getElementsByTagNameNS (NS, "context").getLength ()).isEqualTo (1);
    // exactly one message is left: the document itself
    final NodeList messages = parseReport.getElementsByTagNameNS (NS, "message");
    assertThat (messages.getLength ()).isEqualTo (1);
    final Element payloadMessage = (Element) messages.item (0);
    assertThat (payloadMessage.getAttributeNS (XMLConstants.XML_NS_URI, "id")).isEqualTo (
                                                                                          CVRWriter.ID_DOCUMENT_CONTENT);
    assertThat (payloadMessage.getAttributeNS (NS_CVR, "mime-type")).isEqualTo ("application/xml");
    // UTF-8 XML goes in as a DOM fragment, and then the source encoding says nothing worth writing
    assertThat (payloadMessage.getAttributeNS (NS_CVR, "encoding")).isEqualTo (CVRWriter.ENCODING_DOM);
    assertThat (payloadMessage.hasAttributeNS (NS_CVR, "source-encoding")).isFalse ();
    // the parsed document is embedded as element content, not as escaped text
    assertThat (payloadMessage.getElementsByTagName ("*").getLength ()).isGreaterThan (0);
    // a statement that the step ran carries neither a code nor a severity — both would suggest a
    // finding
    final Element parseDetection = (Element) parseReport.getElementsByTagNameNS (NS, "detection").item (0);
    assertThat (parseDetection.hasAttribute ("code")).isFalse ();
    assertThat (parseDetection.hasAttribute ("severity")).isFalse ();
    // 7 steps + APPLY_RULES twice (xsd + schematron rule set) = 9 reports, the decision last
    assertThat (reports (cvr)).extracting (CVRWriterTest::creator)
                              .containsExactly (CTActionType.PARSE_DOCUMENT.getName (),
                                                CTActionType.DETECT_SCENARIOS.getName (),
                                                CTActionType.SELECT_SCENARIO.getName (),
                                                CTActionType.RETRIEVE_ARTIFACTS.getName (),
                                                CTActionType.PREPARE_RULES.getName (),
                                                CTActionType.APPLY_RULES.getName (),
                                                CTActionType.APPLY_RULES.getName (),
                                                CTActionType.COMPUTE_CONFORMANCE.getName (),
                                                StepDecision.STEP_NAME);
    // the verdict is an attribute a consumer reads without parsing text, and an accepted run
    // carries no error band
    final Element verdict = (Element) reports (cvr).get (8).getElementsByTagNameNS (NS, "detection").item (0);
    assertThat (verdict.getAttributeNS (NS_CVR, "decision")).isEqualTo ("ACCEPT");
    assertThat (verdict.hasAttribute ("severity")).isFalse ();
    // the APPLY_RULES reports carry the rule set identity
    final Element schematronReport = reports (cvr).get (6);
    final Element schema = (Element) schematronReport.getElementsByTagNameNS (NS, "schema").item (0);
    assertThat (schema.getAttribute ("href")).isEqualTo ("simple.sch");
    // XVRL has no "language" attribute — the rule language is stated by its namespace, and it is
    // required
    assertThat (schema.getAttribute ("schematypens")).isEqualTo (CSchematron.NAMESPACE_SCHEMATRON);
    assertThat (schema.getAttributeNS (NS_CVR, "phase")).isEqualTo ("#ALL");
  }

  @Test
  public void testNonUtf8SourceIsEmbeddedAsBase64 () throws Exception
  {
    final Document cvr = serialize (TestResources.Simple.SIMPLE_LATIN1);

    final NodeList messages = reports (cvr).get (0).getElementsByTagNameNS (NS, "message");
    final Element payloadMessage = (Element) messages.item (0);
    // transcoding into the UTF-8 report would lose the original bytes, so the source travels base64
    assertThat (payloadMessage.getAttributeNS (NS_CVR, "encoding")).isEqualTo (CVRWriter.ENCODING_BASE64);
    assertThat (payloadMessage.getAttributeNS (NS_CVR, "source-encoding")).isEqualTo ("ISO-8859-1");
    assertThat (payloadMessage.getElementsByTagName ("*").getLength ()).isZero ();
    final byte [] decoded = Base64.getMimeDecoder ().decode (payloadMessage.getTextContent ());
    assertThat (new String (decoded, StandardCharsets.ISO_8859_1)).contains ("encoding=\"ISO-8859-1\"")
                                                                  .contains ("Maßnahme");
  }

  @Test
  public void testScenarioDetectionsCarryIdAndLocation () throws Exception
  {
    final Document cvr = serialize (TestResources.Simple.SIMPLE_VALID);

    final Element detectReport = reports (cvr).get (1);
    final Element detection = (Element) detectReport.getElementsByTagNameNS (NS, "detection").item (0);
    assertThat (detection.getAttributeNS (NS_CVR, "scenario-id")).isEqualTo ("Simple");
    // severity is omitted for scenario detection, the code would only restate the creator
    assertThat (detection.hasAttribute ("severity")).isFalse ();
    assertThat (detection.hasAttribute ("code")).isFalse ();
    // the location points into the scenario configuration so the scenario can be looked up
    final Element location = (Element) detection.getElementsByTagNameNS (NS, "location").item (0);
    assertThat (location.getAttribute ("xpath")).isEqualTo ("/*:scenarios/*:scenario[*:name='Simple']");
  }

  @Test
  public void testSelectedScenarioIsEmbeddedInFull () throws Exception
  {
    final Document cvr = serialize (TestResources.Simple.SIMPLE_VALID);

    final Element selectReport = reports (cvr).get (2);
    final NodeList messages = selectReport.getElementsByTagNameNS (NS, "message");
    assertThat (messages.getLength ()).isEqualTo (2);
    final Element scenarioMessage = (Element) messages.item (1);
    assertThat (scenarioMessage.getAttributeNS (XMLConstants.XML_NS_URI, "id")).isEqualTo (
                                                                                           CVRWriter.ID_SCENARIO_CONTENT);
    // scenario configurations are UTF-8 by definition, so the scenario is always embedded as a DOM
    // fragment
    assertThat (scenarioMessage.getAttributeNS (NS_CVR, "encoding")).isEqualTo (CVRWriter.ENCODING_DOM);
    final Element scenario = (Element) scenarioMessage.getElementsByTagName ("*").item (0);
    assertThat (scenario.getLocalName ()).isEqualTo ("scenario");
    assertThat (scenario.getElementsByTagNameNS (Scenario2Marshaller.NAMESPACE_URI, "name").item (0).getTextContent ())
                                                                                                                       .isEqualTo ("Simple");
  }

  @Test
  public void testFindingsAppearWithDigestAndCodes () throws Exception
  {
    final Document cvr = serialize (TestResources.Simple.SCHEMATRON_INVALID);

    assertThat (cvr.getDocumentElement ().getAttributeNS (NS_CVR, "conformant")).isEqualTo ("false");
    final Element schematronReport = reports (cvr).get (6);
    final Element digest = (Element) schematronReport.getElementsByTagNameNS (NS, "digest").item (0);
    assertThat (digest.getAttribute ("valid")).isEqualTo ("false");
    assertThat (digest.getAttribute ("error-count")).isEqualTo ("1");
    assertThat (digest.getAttribute ("error-codes")).isEqualTo ("content-1");
  }

  @Test
  public void testCancelledRunStillSerializesAsPartialCvr () throws Exception
  {
    final Document cvr = serialize (TestResources.Simple.NOT_WELLFORMED);
    final Element root = cvr.getDocumentElement ();

    assertThat (root.getAttributeNS (NS_CVR, "status")).isEqualTo ("CANCELLED");
    assertThat (root.getAttributeNS (NS_CVR, "conformant")).isEqualTo ("false");
    // only the executed step is reported — plus the decision, which always runs and rejects a
    // cancelled run
    assertThat (reports (cvr)).extracting (CVRWriterTest::creator)
                              .containsExactly ("parse-document", "decision-recommendation");
    final Element verdict = (Element) reports (cvr).get (1).getElementsByTagNameNS (NS, "detection").item (0);
    assertThat (verdict.getAttributeNS (NS_CVR, "decision")).isEqualTo ("REJECT");
    // failed content is never echoed into the report (injection safety)
    final NodeList messages = cvr.getElementsByTagNameNS (NS, "message");
    for (int i = 0; i < messages.getLength (); i++)
    {
      assertThat (((Element) messages.item (i)).getAttributeNS (NS_CVR, "mime-type")).isEmpty ();
    }
    final Element digest = (Element) cvr.getElementsByTagNameNS (NS, "digest").item (0);
    assertThat (digest.getAttribute ("valid")).isEqualTo ("false");
    assertThat (digest.getAttribute ("error-count")).isEqualTo ("1");
    // one detection already states its severity, so the digest does not repeat it
    assertThat (digest.hasAttribute ("worst")).isFalse ();
  }
}
