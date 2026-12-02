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
package com.helger.phosit.validator.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.List;
import java.util.Properties;
import java.util.function.Function;

import org.conformatron.api.model.action.CTStepResult;
import org.conformatron.api.model.detection.CTDetection;
import org.conformatron.api.model.detection.CTStandardSeverity;
import org.conformatron.api.model.rule.CTPreparedRuleSet;
import org.conformatron.api.model.source.CTReadResource;
import org.conformatron.api.model.validation.CTResolvedValidationArtifact;
import org.conformatron.api.model.validation.CTValidationArtifactReference;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.ThreadSafe;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsLinkedHashMap;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsOrderedMap;
import com.helger.phosit.validator.core.config.Scenario;
import com.helger.phosit.validator.core.config.ScenarioMatch;
import com.helger.phosit.validator.core.config.ScenarioSet;
import com.helger.phosit.validator.core.model.ArtifactReference;
import com.helger.phosit.validator.core.model.ConformanceTarget;
import com.helger.phosit.validator.core.model.DetectionList;
import com.helger.phosit.validator.core.model.ParsedXmlSource;
import com.helger.phosit.validator.core.report.CVRWriter;
import com.helger.phosit.validator.core.repo.ArtifactResolver;
import com.helger.phosit.validator.core.step.StepApplyRules;
import com.helger.phosit.validator.core.step.StepComputeConformance;
import com.helger.phosit.validator.core.step.StepDetectScenarios;
import com.helger.phosit.validator.core.step.StepParseDocument;
import com.helger.phosit.validator.core.step.StepPrepareRules;
import com.helger.phosit.validator.core.step.StepResult;
import com.helger.phosit.validator.core.step.StepRetrieveArtifacts;
import com.helger.phosit.validator.core.step.StepSelectScenario;

/**
 * The validation engine: runs the pipeline parse - detect - select - retrieve - prepare - apply -
 * conformance - decision along its scenarios. A step that does not succeed ends the run, which is
 * still reported. One instance may serve many threads.
 *
 * @author Andreas Schmitz
 */
@ThreadSafe
public class ConformanceValidator
{
  private static final Logger LOGGER = LoggerFactory.getLogger (ConformanceValidator.class);

  private static final String PROPERTIES = "/phosit-validator-engine.properties";

  private final List <Scenario> m_aScenarios;
  private final boolean m_bResolveInArchive;
  private volatile CVRWriter m_aWriter = _createDefaultWriter ();

  public ConformanceValidator (@NonNull final ScenarioSet aScenarios)
  {
    this (aScenarios.scenarios (), false);
  }

  /**
   * @param aScenarios
   *        the scenarios, possibly of several configurations
   * @param bResolveInArchive
   *        <code>true</code> if the artifact repositories live inside an archive
   */
  public ConformanceValidator (@NonNull @Nonempty final List <Scenario> aScenarios, final boolean bResolveInArchive)
  {
    ValueEnforcer.notEmpty (aScenarios, "Scenarios");
    m_aScenarios = List.copyOf (aScenarios);
    m_bResolveInArchive = bResolveInArchive;
    // Fail early for a repository that can not be used
    m_aScenarios.forEach (x -> new ArtifactResolver (x.getRepository ().getRepository (), bResolveInArchive));
  }

  /** @return The engine validating against these artifacts only, see {@link Scenario#adHoc}. */
  public static @NonNull ConformanceValidator adHoc (@NonNull @Nonempty final List <URI> aArtifacts,
                                                     @Nullable final URI aRepository,
                                                     final boolean bResolveInArchive)
  {
    return new ConformanceValidator (List.of (Scenario.adHoc (aArtifacts, aRepository, bResolveInArchive)),
                                     bResolveInArchive);
  }

  /** @return The engine validating against a single Schematron. */
  public static @NonNull ConformanceValidator adHoc (@NonNull final URI aSchematron, final boolean bResolveInArchive)
  {
    return adHoc (List.of (aSchematron), null, bResolveInArchive);
  }

  private static @NonNull CVRWriter _createDefaultWriter ()
  {
    final Properties aProps = new Properties ();
    try (final InputStream aIS = ConformanceValidator.class.getResourceAsStream (PROPERTIES))
    {
      aProps.load (aIS);
    }
    catch (final IOException ex)
    {
      throw new UncheckedIOException ("Unable to load " + PROPERTIES, ex);
    }
    return new CVRWriter (aProps.getProperty ("validator.name"), aProps.getProperty ("validator.version"));
  }

  /** @return The name of the engine as the report states it. */
  public @NonNull String getName ()
  {
    return m_aWriter.getValidatorName ();
  }

  public @NonNull String getVersion ()
  {
    return m_aWriter.getValidatorVersion ();
  }

  /** Let an embedding application name itself in the report. */
  public @NonNull ConformanceValidator setEngineInformation (@NonNull @Nonempty final String sName,
                                                             @NonNull @Nonempty final String sVersion)
  {
    m_aWriter = new CVRWriter (sName, sVersion);
    return this;
  }

  public @NonNull ValidationResult validate (@NonNull final CTReadResource aInput)
  {
    return validate (aInput, null);
  }

  /**
   * @param aInput
   *        the document
   * @param sRequestedScenarioID
   *        name or coordinate of the scenario to use, or <code>null</code> to detect it
   * @return the result, also for a cancelled run
   */
  public @NonNull ValidationResult validate (@NonNull final CTReadResource aInput,
                                             @Nullable final String sRequestedScenarioID)
  {
    ValueEnforcer.notNull (aInput, "Input");
    LOGGER.info ("Checking content of " + aInput.getName ());
    final long nStart = System.currentTimeMillis ();
    final ValidationResult ret = _run (aInput, sRequestedScenarioID);
    LOGGER.info ("Finished check of " +
                 aInput.getName () +
                 " in " +
                 (System.currentTimeMillis () - nStart) +
                 "ms - " +
                 ret.getDecision ());
    return ret;
  }

  private @NonNull ValidationResult _run (@NonNull final CTReadResource aInput, @Nullable final String sRequestedID)
  {
    final CVRWriter aWriter = m_aWriter;
    final StepResult <ParsedXmlSource> aParse = StepParseDocument.execute (aInput);
    if (!aParse.isSuccess ())
      return new ValidationResult (aWriter, aParse, null, null, null, null, null, null);
    final String sResourceID = aInput.getName ();

    final var aDetect = StepDetectScenarios.execute (m_aScenarios, aParse.value (), sRequestedID);
    if (!aDetect.isSuccess ())
      return new ValidationResult (aWriter, aParse, aDetect, null, null, null, null, null);

    final var aSelect = StepSelectScenario.execute (aDetect.value ());
    if (!aSelect.isSuccess ())
      return new ValidationResult (aWriter, aParse, aDetect, aSelect, null, null, null, null);
    final List <ScenarioMatch> aApplied = aSelect.value ();

    // Step 5: every resource in the repository it names, so each retrieval stays confined to one
    final ICommonsList <CTResolvedValidationArtifact> aArtifacts = new CommonsArrayList <> ();
    final ICommonsList <CTDetection> aRetrieveDetections = new CommonsArrayList <> ();
    final ICommonsOrderedMap <ScenarioMatch, ICommonsList <CTResolvedValidationArtifact>> aByScenario = new CommonsLinkedHashMap <> ();
    boolean bRetrievedAll = true;
    for (final ScenarioMatch aMatch : aApplied)
    {
      final ICommonsList <CTResolvedValidationArtifact> aOfScenario = new CommonsArrayList <> ();
      for (final var aGroup : _groupByRepository (aMatch.getArtifactReferences (), x -> x).entrySet ())
      {
        final URI aRepository = aMatch.getScenario ().getRepository (_nameOf (aGroup.getKey ())).getRepository ();
        final var aResult = StepRetrieveArtifacts.execute (new ArtifactResolver (aRepository, m_bResolveInArchive),
                                                           aGroup.getValue (),
                                                           sResourceID);
        aOfScenario.addAll (aResult.value ());
        aRetrieveDetections.addAll (aResult.detections ().getAll ());
        bRetrievedAll &= aResult.isSuccess ();
      }
      aArtifacts.addAll (aOfScenario);
      aByScenario.put (aMatch, aOfScenario);
    }
    final var aRetrieve = new StepResult <> (_status (bRetrievedAll),
                                             aArtifacts,
                                             new DetectionList (aRetrieveDetections));
    if (!aRetrieve.isSuccess ())
      return new ValidationResult (aWriter, aParse, aDetect, aSelect, aRetrieve, null, null, null);

    // Step 6: compiled in the same repository, whose cache keeps this cheap across documents
    final ICommonsList <CTPreparedRuleSet> aRuleSets = new CommonsArrayList <> ();
    final ICommonsList <CTDetection> aPrepareDetections = new CommonsArrayList <> ();
    boolean bPreparedAll = true;
    for (final var aEntry : aByScenario.entrySet ())
      for (final var aGroup : _groupByRepository (aEntry.getValue (), CTResolvedValidationArtifact::getReference)
                                                                                                                 .entrySet ())
      {
        final var aResult = StepPrepareRules.execute (aEntry.getKey ()
                                                            .getScenario ()
                                                            .getRepository (_nameOf (aGroup.getKey ())),
                                                      aGroup.getValue (),
                                                      sResourceID);
        aRuleSets.addAll (aResult.value ());
        aPrepareDetections.addAll (aResult.detections ().getAll ());
        bPreparedAll &= aResult.isSuccess ();
      }
    final var aPrepare = new StepResult <ICommonsList <CTPreparedRuleSet>> (_status (bPreparedAll),
                                                                            aRuleSets,
                                                                            new DetectionList (aPrepareDetections));
    if (!aPrepare.isSuccess ())
      return new ValidationResult (aWriter, aParse, aDetect, aSelect, aRetrieve, aPrepare, null, null);

    // Step 7: a rule declared by several scenarios takes the level of the last one
    final ICommonsOrderedMap <String, CTStandardSeverity> aOverrides = new CommonsLinkedHashMap <> ();
    aApplied.forEach (x -> aOverrides.putAll (x.getScenario ().getSeverityOverrides ()));
    final var aApply = StepApplyRules.execute (aParse.value (), aRuleSets, aOverrides);
    if (!aApply.isSuccess ())
      return new ValidationResult (aWriter, aParse, aDetect, aSelect, aRetrieve, aPrepare, aApply, null);

    final var aConformance = StepComputeConformance.execute (aApply.value (),
                                                             aApplied.stream ()
                                                                     .map (ConformanceTarget::ofScenario)
                                                                     .toList ());
    return new ValidationResult (aWriter, aParse, aDetect, aSelect, aRetrieve, aPrepare, aApply, aConformance);
  }

  private static @NonNull CTStepResult _status (final boolean bSuccess)
  {
    return bSuccess ? CTStepResult.SUCCESS : CTStepResult.FAILURE;
  }

  private static @Nullable String _nameOf (@NonNull final String sKey)
  {
    return sKey.isEmpty () ? null : sKey;
  }

  /** Grouped by the repository name in declaration order; the empty key stands for "none named". */
  private static <T> @NonNull ICommonsOrderedMap <String, ICommonsList <T>> _groupByRepository (@NonNull final List <T> aItems,
                                                                                                @NonNull final Function <T, CTValidationArtifactReference> aReference)
  {
    final ICommonsOrderedMap <String, ICommonsList <T>> ret = new CommonsLinkedHashMap <> ();
    for (final T aItem : aItems)
    {
      final String sName = aReference.apply (aItem) instanceof final ArtifactReference x ? x.repository () : null;
      ret.computeIfAbsent (sName == null ? "" : sName, k -> new CommonsArrayList <> ()).add (aItem);
    }
    return ret;
  }
}
