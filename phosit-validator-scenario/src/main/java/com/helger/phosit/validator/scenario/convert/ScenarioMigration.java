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
package com.helger.phosit.validator.scenario.convert;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Document;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.phosit.validator.scenario.v2.Scenario2Marshaller;
import com.helger.phosit.validator.scenario.v2.Scenarios;
import com.helger.phosit.validator.scenario.v3.Scenario3Marshaller;
import com.helger.xml.XMLHelper;
import com.helger.xml.serialize.read.DOMReader;

/**
 * Migrates a scenario configuration of version 2 to version 3. Missing coordinates are proposed, and only written in
 * when a group ID is given and the proposals are accepted. Writing the result is left to the caller.
 *
 * @author Andreas Schmitz
 */
@Immutable
public final class ScenarioMigration
{
  /** The group ID the proposals are made with as long as no real one is given. */
  public static final String PLACEHOLDER_GROUP_ID = "your-group-id";

  private ScenarioMigration ()
  {}

  /**
   * @param aSource
   *        the configuration to migrate
   * @param sGroupID
   *        the group ID of the proposed coordinates. If <code>null</code>, the proposals are made with
   *        {@link #PLACEHOLDER_GROUP_ID} and can not be accepted.
   * @param sVersion
   *        the version of the proposed coordinates
   * @param bAcceptProposals
   *        <code>true</code> to write the proposed coordinates into the result
   * @return the result
   * @throws IOException
   *         if the file can not be read
   * @throws IllegalStateException
   *         if the file is a version 2 configuration that violates its XML Schema
   */
  public static @NonNull MigrationResult toVersion3 (@NonNull final Path aSource,
                                                     @Nullable final String sGroupID,
                                                     @NonNull @Nonempty final String sVersion,
                                                     final boolean bAcceptProposals) throws IOException
  {
    ValueEnforcer.notNull (aSource, "Source");
    final byte [] aBytes = Files.readAllBytes (aSource);
    final Document aDoc = DOMReader.readXMLDOM (aBytes);
    final String sNamespace = aDoc == null ? null : XMLHelper.getNamespaceURI (aDoc.getDocumentElement ());
    if (!Scenario2Marshaller.NAMESPACE_URI.equals (sNamespace))
      return new MigrationResult (Scenario3Marshaller.NAMESPACE_URI.equals (sNamespace)
                                    ? EMigrationOutcome.ALREADY_VERSION_3
                                    : EMigrationOutcome.NO_SCENARIO_CONFIGURATION,
                                  sNamespace,
                                  new CommonsArrayList <> (),
                                  new ErrorList (),
                                  null);

    final ErrorList aReadErrors = new ErrorList ();
    final Scenario2Marshaller aMarshaller = new Scenario2Marshaller ();
    aMarshaller.setCollectErrors (aReadErrors);
    final Scenarios aSrc = aMarshaller.read (aBytes);
    if (aSrc == null)
      throw new IllegalStateException ("Failed to read the scenario configuration " + aSource + ": " + aReadErrors);

    final var aConverted = ScenarioConverter.toVersion3 (aSrc);
    final String sRealGroupID = sGroupID == null ? PLACEHOLDER_GROUP_ID : sGroupID;
    final ICommonsList <CoordinateProposal> aProposals = CoordinateProposals.propose (aConverted, sRealGroupID, sVersion);
    if (!aProposals.isEmpty () && (sGroupID == null || !bAcceptProposals))
      return new MigrationResult (EMigrationOutcome.COORDINATES_PROPOSED, sNamespace, aProposals, new ErrorList (), null);
    CoordinateProposals.apply (aConverted, sRealGroupID, sVersion);

    final ErrorList aFindings = new ErrorList ();
    ScenarioConverter.checkVersion3 (aConverted, aFindings);
    final boolean bError = aFindings.containsAtLeastOneError ();
    return new MigrationResult (bError ? EMigrationOutcome.NOT_EXPRESSIBLE : EMigrationOutcome.CONVERTED,
                                sNamespace,
                                aProposals,
                                aFindings,
                                bError ? null : aConverted);
  }
}
