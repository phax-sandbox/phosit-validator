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

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import com.helger.collection.commons.ICommonsList;
import com.helger.phosit.validator.core.TestHelper;
import com.helger.phosit.validator.core.ValidationResult;
import com.helger.phosit.validator.core.config.ScenarioMatch;
import com.helger.phosit.validator.core.config.ScenarioSet;
import com.helger.phosit.validator.core.model.ParsedXmlSource;
import com.helger.phosit.validator.core.step.StepDetectScenarios;
import com.helger.phosit.validator.core.step.StepParseDocument;
import com.helger.phosit.validator.core.step.StepResult;
import com.helger.phosit.validator.core.step.StepSelectScenario;
import com.helger.phosit.validator.testdata.TestResources;
import com.helger.phosit.validator.xvrl.CXVRL;

/**
 * The three shapes a {@code detect-scenarios} report can take — no match, exactly one match,
 * several matches — as asserted behaviour and, at the same time, as the reference examples under
 * {@code e2e/examples/}. Keeping the examples generated instead of hand-written keeps them from
 * drifting away from the writer.
 */
public class DetectScenariosReportTest
{

  private static final String NS = CXVRL.NAMESPACE_URI;

  private static final String NS_CVR = CVRProfile.NAMESPACE_URI;

  private final CVRWriter writer = new CVRWriter ("KoSIT XML Validator (canonical pipeline)", "2.0.0-SNAPSHOT");

  /**
   * Runs steps 2–4 only: the scenario reports are complete after step 4, and stopping there keeps
   * the examples readable.
   */
  private Document serialize (final URI scenarios, final URI document, final String exampleName) throws Exception
  {
    final ScenarioSet configuration = TestHelper.load (scenarios);
    final StepResult <ParsedXmlSource> parsed = StepParseDocument.execute (TestHelper.read (document));
    assertThat (parsed.isSuccess ()).isTrue ();

    final StepResult <ICommonsList <ScenarioMatch>> detected = StepDetectScenarios.execute (configuration.scenarios (),
                                                                                            parsed.value (),
                                                                                            null);
    final StepResult <ICommonsList <ScenarioMatch>> selected = detected.isSuccess () ? StepSelectScenario.execute (detected.value ())
                                                                                     : null;

    final ByteArrayOutputStream out = new ByteArrayOutputStream ();
    this.writer.write (new ValidationResult (this.writer, parsed, detected, selected, null, null, null, null), out);

    // CVR is a profile of XVRL: a report that does not satisfy the profile is not a CVR report
    CVRAssert.assertValidCvr (exampleName, out.toByteArray ());

    final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance ();
    factory.setNamespaceAware (true);
    factory.setFeature (XMLConstants.FEATURE_SECURE_PROCESSING, true);
    return factory.newDocumentBuilder ().parse (new ByteArrayInputStream (out.toByteArray ()));
  }

  private static Element report (final Document cvr, final String creator)
  {
    final NodeList reports = cvr.getElementsByTagNameNS (NS, "report");
    for (int i = 0; i < reports.getLength (); i++)
    {
      final Element report = (Element) reports.item (i);
      final Element creatorElement = (Element) report.getElementsByTagNameNS (NS, "creator").item (0);
      if (creator.equals (creatorElement.getAttribute ("name")))
      {
        return report;
      }
    }
    return null;
  }

  private static NodeList detections (final Element report)
  {
    return report.getElementsByTagNameNS (NS, "detection");
  }

  @Test
  public void testNoScenarioMatches () throws Exception
  {
    final Document cvr = serialize (TestResources.Simple.SCENARIOS_WITH_SCH,
                                    TestResources.Simple.UNKNOWN,
                                    "detect-scenarios-no-match.xml");

    // no match cancels the process — the run is reported as such, and the step reports an error
    assertThat (cvr.getDocumentElement ().getAttributeNS (NS_CVR, "status")).isEqualTo ("CANCELLED");
    final Element detect = report (cvr, "detect-scenarios");
    final Element digest = (Element) detect.getElementsByTagNameNS (NS, "digest").item (0);
    assertThat (digest.getAttribute ("valid")).isEqualTo ("false");
    assertThat (digest.getAttribute ("error-count")).isEqualTo ("1");
    assertThat (detections (detect).getLength ()).isEqualTo (1);
    final Element detection = (Element) detections (detect).item (0);
    assertThat (detection.getAttribute ("code")).isEqualTo (StepDetectScenarios.CODE_NO_SCENARIO_MATCHED);
    // an error keeps its severity even though scenario detection otherwise omits it
    assertThat (detection.getAttribute ("severity")).isEqualTo ("error");
    // no scenario, hence no scenario id and no location
    assertThat (detection.hasAttributeNS (NS_CVR, "scenario-id")).isFalse ();
    // select-scenario never ran
    assertThat (report (cvr, "select-scenario")).isNull ();
  }

  @Test
  public void testExactlyOneScenarioMatches () throws Exception
  {
    final Document cvr = serialize (TestResources.Simple.SCENARIOS_WITH_SCH,
                                    TestResources.Simple.SIMPLE_VALID,
                                    "detect-scenarios-single-match.xml");

    final Element detect = report (cvr, "detect-scenarios");
    assertThat (detections (detect).getLength ()).isEqualTo (1);
    final Element detection = (Element) detections (detect).item (0);
    assertThat (detection.getAttributeNS (NS_CVR, "scenario-id")).isEqualTo ("Simple");
    assertThat (detection.getElementsByTagNameNS (NS, "location").getLength ()).isEqualTo (1);
    // selection is a pass-through and embeds the selected scenario
    final Element select = report (cvr, "select-scenario");
    assertThat (detections (select).getLength ()).isEqualTo (1);
    assertThat (select.getElementsByTagNameNS (NS, "message").getLength ()).isEqualTo (2);
  }

  @Test
  public void testAScenarioWithoutMatchIsAppliedInAddition () throws Exception
  {
    final Document cvr = serialize (TestResources.Simple.SCENARIOS_WITH_UNCONDITIONAL,
                                    TestResources.Simple.SIMPLE_VALID,
                                    "detect-scenarios-with-unconditional.xml");

    // detection lists the matched scenario and the unconditional one ...
    final Element detect = report (cvr, "detect-scenarios");
    assertThat (detections (detect).getLength ()).isEqualTo (2);
    assertThat (((Element) detections (detect).item (0)).getAttributeNS (NS_CVR, "scenario-id")).isEqualTo ("Simple");
    assertThat (((Element) detections (detect).item (1)).getAttributeNS (NS_CVR, "scenario-id")).isEqualTo ("Always");
    // ... and selection applies both, the matched one first, each with its embedded declaration -
    // no ambiguity
    final Element select = report (cvr, "select-scenario");
    assertThat (detections (select).getLength ()).isEqualTo (2);
    assertThat (((Element) detections (select).item (0)).getAttributeNS (NS_CVR, "scenario-id")).isEqualTo ("Simple");
    assertThat (((Element) detections (select).item (1)).getAttributeNS (NS_CVR, "scenario-id")).isEqualTo ("Always");
    assertThat (select.getElementsByTagNameNS (NS, "message").getLength ()).isEqualTo (4);
  }

  @Test
  public void testSeveralScenariosMatch () throws Exception
  {
    final Document cvr = serialize (TestResources.Simple.SCENARIOS_AMBIGUOUS,
                                    TestResources.Simple.SIMPLE_VALID,
                                    "detect-scenarios-multiple-matches.xml");

    // detection succeeds with one detection per candidate ...
    final Element detect = report (cvr, "detect-scenarios");
    assertThat ((Element) detect.getElementsByTagNameNS (NS, "digest").item (0)).extracting (d -> d.getAttribute (
                                                                                                                  "valid"))
                                                                                .isEqualTo ("true");
    assertThat (detections (detect).getLength ()).isEqualTo (2);
    assertThat (((Element) detections (detect).item (0)).getAttributeNS (NS_CVR, "scenario-id")).isEqualTo ("Simple");
    assertThat (((Element) detections (detect).item (1)).getAttributeNS (NS_CVR, "scenario-id")).isEqualTo (
                                                                                                            "Simple (second opinion)");
    // ... and selection is where the ambiguity becomes a reportable failure
    final Element select = report (cvr, "select-scenario");
    final Element detection = (Element) detections (select).item (0);
    assertThat (detection.getAttribute ("code")).isEqualTo (StepSelectScenario.CODE_SCENARIO_AMBIGUOUS);
    assertThat (detection.getAttribute ("severity")).isEqualTo ("error");
    assertThat (cvr.getDocumentElement ().getAttributeNS (NS_CVR, "status")).isEqualTo ("CANCELLED");
  }
}
