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

import java.net.URI;
import java.util.List;

import org.conformatron.api.model.scenario.CTScenarioMatch;
import org.conformatron.api.model.source.CTParsedValidationSource;
import org.conformatron.api.model.validation.CTValidationArtifactReference;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.phosit.validator.core.model.ArtifactReference;
import com.helger.phosit.validator.scenario.ScenarioHelper;
import com.helger.phosit.validator.scenario.v3.ResourceType;
import com.helger.phosit.validator.scenario.v3.ValidateWithSchematronType;

/**
 * A scenario that applies to a document.
 *
 * @author Andreas Schmitz
 */
@Immutable
public final class ScenarioMatch implements CTScenarioMatch
{
  private final Scenario m_aScenario;
  private final boolean m_bUserSelected;
  private final CTParsedValidationSource m_aParsedSource;
  private final List <CTValidationArtifactReference> m_aReferences;

  /**
   * @param aScenario
   *        the scenario
   * @param bUserSelected
   *        <code>true</code> if the caller named it instead of the match expression
   * @param aParsedSource
   *        the document
   */
  public ScenarioMatch (@NonNull final Scenario aScenario,
                        final boolean bUserSelected,
                        @NonNull final CTParsedValidationSource aParsedSource)
  {
    ValueEnforcer.notNull (aScenario, "Scenario");
    ValueEnforcer.notNull (aParsedSource, "ParsedSource");
    m_aScenario = aScenario;
    m_bUserSelected = bUserSelected;
    m_aParsedSource = aParsedSource;

    final ICommonsList <CTValidationArtifactReference> aReferences = new CommonsArrayList <> ();
    final var aDeclaration = aScenario.getDeclaration ();
    if (aDeclaration.getValidateWithXmlSchema () != null)
      for (final ResourceType aResource : aDeclaration.getValidateWithXmlSchema ().getResource ())
        aReferences.add (_reference (aResource, null));
    for (final ValidateWithSchematronType aSchematron : aDeclaration.getValidateWithSchematron ())
      aReferences.add (_reference (aSchematron.getResource (), aSchematron.getCompiler ()));
    m_aReferences = List.copyOf (aReferences);
  }

  private static @NonNull ArtifactReference _reference (@NonNull final ResourceType aResource,
                                                        @Nullable final String sCompilerID)
  {
    return new ArtifactReference (URI.create (aResource.getLocation ()),
                                  ScenarioHelper.getCoordinateID (aResource),
                                  sCompilerID,
                                  aResource.getRepository ());
  }

  public @NonNull Scenario getScenario ()
  {
    return m_aScenario;
  }

  /** @return The declared coordinate of the scenario, or else its name. */
  public @NonNull String getScenarioID ()
  {
    final String ret = m_aScenario.getDeclaredID ();
    return ret != null ? ret : m_aScenario.getName ();
  }

  public @NonNull String getScenarioName ()
  {
    return m_aScenario.getName ();
  }

  public @Nullable String getMatchExpression ()
  {
    return m_bUserSelected ? null : m_aScenario.getDeclaration ().getMatch ();
  }

  public @Nullable String getMatchedValue ()
  {
    return null;
  }

  public boolean isUserSelected ()
  {
    return m_bUserSelected;
  }

  /** @return <code>true</code> if it applies without having been matched or named */
  public boolean isUnconditional ()
  {
    return !m_bUserSelected && m_aScenario.isUnconditional ();
  }

  /** @return An XPath selecting this scenario within its configuration. */
  public @NonNull String getConfigurationLocation ()
  {
    return "/*:scenarios/*:scenario[*:name='" + m_aScenario.getName () + "']";
  }

  public @NonNull List <CTValidationArtifactReference> getArtifactReferences ()
  {
    return m_aReferences;
  }

  public @NonNull CTParsedValidationSource getParsedSource ()
  {
    return m_aParsedSource;
  }
}
