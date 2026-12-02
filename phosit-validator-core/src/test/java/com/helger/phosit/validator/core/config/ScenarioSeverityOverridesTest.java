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
package com.helger.phosit.validator.core.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.conformatron.api.model.detection.CTStandardSeverity;
import org.junit.jupiter.api.Test;

import com.helger.phosit.validator.core.TestHelper;
import com.helger.phosit.validator.scenario.v3.CustomErrorLevelType;
import com.helger.phosit.validator.scenario.v3.ErrorLevelType;
import com.helger.phosit.validator.scenario.v3.ResourceType;
import com.helger.phosit.validator.scenario.v3.ScenarioXmlType;
import com.helger.phosit.validator.scenario.v3.ValidateWithSchematronType;

/**
 * Tests the <code>customLevel</code> semantics of {@link Scenario#getSeverityOverrides()}.
 *
 * @author Andreas Schmitz
 */
public final class ScenarioSeverityOverridesTest
{
  private static CustomErrorLevelType _level (final ErrorLevelType eLevel, final String... aRules)
  {
    final CustomErrorLevelType ret = new CustomErrorLevelType ();
    ret.setLevel (eLevel);
    for (final String sRule : aRules)
      ret.getRules ().add (sRule);
    return ret;
  }

  private static Map <String, CTStandardSeverity> _overrides (final CustomErrorLevelType... aFirst)
  {
    final ScenarioXmlType aDeclaration = new ScenarioXmlType ();
    aDeclaration.setName ("scenario");
    for (final CustomErrorLevelType aLevel : aFirst)
    {
      // one rule set per level: the overrides of all rule sets are collected
      final ValidateWithSchematronType aSchematron = new ValidateWithSchematronType ();
      final ResourceType aResource = new ResourceType ();
      aResource.setName ("rules");
      aResource.setLocation ("rules.xsl");
      aSchematron.setResource (aResource);
      aSchematron.addCustomLevel (aLevel);
      aDeclaration.addValidateWithSchematron (aSchematron);
    }
    return new Scenario (aDeclaration, null, TestHelper.createRepository (), Map.of (), null).getSeverityOverrides ();
  }

  @Test
  public void testLevelMappingCoversBothDirections ()
  {
    final Map <String, CTStandardSeverity> aMap = _overrides (_level (ErrorLevelType.INFORMATION, "BR-CL-10"),
                                                              _level (ErrorLevelType.WARNING, "BR-CL-21", "BR-CL-23"),
                                                              _level (ErrorLevelType.ERROR, "UBL-CR-646"));
    assertEquals (CTStandardSeverity.NONE, aMap.get ("BR-CL-10"));
    assertEquals (CTStandardSeverity.WARNING, aMap.get ("BR-CL-21"));
    assertEquals (CTStandardSeverity.WARNING, aMap.get ("BR-CL-23"));
    assertEquals (CTStandardSeverity.ERROR, aMap.get ("UBL-CR-646"));
    assertNull (aMap.get ("BR-DE-01"));
  }

  @Test
  public void testScenarioWithoutOverrides ()
  {
    assertTrue (_overrides ().isEmpty ());
  }
}
