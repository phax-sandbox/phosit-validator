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
package com.helger.phosit.validator.scenario;

import java.util.List;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.string.StringHelper;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.diver.api.coord.DVRCoordinate;
import com.helger.phosit.validator.scenario.v3.AbstractCoordinateType;
import com.helger.phosit.validator.scenario.v3.RepositoryType;
import com.helger.phosit.validator.scenario.v3.ResourceType;
import com.helger.phosit.validator.scenario.v3.ScenarioXmlType;
import com.helger.phosit.validator.scenario.v3.Scenarios;
import com.helger.phosit.validator.scenario.v3.ValidateWithSchematronType;

/**
 * Queries on the JAXB model of scenario configuration version 3, which is also the version independent model: version 2
 * configurations are converted into it.
 *
 * @author Philip Helger
 */
@Immutable
public final class ScenarioHelper
{
  private ScenarioHelper ()
  {}

  /**
   * @return The coordinate exactly as written, joined with <code>:</code>, or <code>null</code> if none is declared. Use
   *         {@link DVRCoordinate#parseOrThrow(String)} to check whether it is a valid DVR coordinate.
   */
  public static @Nullable String getCoordinateID (@NonNull final AbstractCoordinateType aObj)
  {
    ValueEnforcer.notNull (aObj, "Object");
    if (StringHelper.isEmpty (aObj.getGroupId ()) ||
        StringHelper.isEmpty (aObj.getArtifactId ()) ||
        StringHelper.isEmpty (aObj.getVersion ()))
      return null;
    return DVRCoordinate.getAsSingleID (aObj.getGroupId (),
                                        aObj.getArtifactId (),
                                        aObj.getVersion (),
                                        aObj.getClassifier ());
  }

  /**
   * Set the coordinate parts from the single ID layout <code>group:artifact:version[:classifier]</code>. The parts are
   * taken as they are. An ID of another layout, including <code>null</code>, is ignored.
   */
  public static void setCoordinateID (@NonNull final AbstractCoordinateType aObj, @Nullable final String sCoordinateID)
  {
    ValueEnforcer.notNull (aObj, "Object");
    final List <String> aParts = StringHelper.getExploded (DVRCoordinate.PART_SEPARATOR, sCoordinateID);
    if (aParts.size () < 3 || aParts.size () > 4 || aParts.stream ().anyMatch (StringHelper::isEmpty))
      return;
    aObj.setGroupId (aParts.get (0));
    aObj.setArtifactId (aParts.get (1));
    aObj.setVersion (aParts.get (2));
    aObj.setClassifier (aParts.size () > 3 ? aParts.get (3) : null);
  }

  /** @return The XML Schema resources followed by the Schematron resources of the scenario. */
  @ReturnsMutableCopy
  public static @NonNull ICommonsList <ResourceType> getAllResources (@NonNull final ScenarioXmlType aScenario)
  {
    ValueEnforcer.notNull (aScenario, "Scenario");
    final ICommonsList <ResourceType> ret = new CommonsArrayList <> ();
    if (aScenario.getValidateWithXmlSchema () != null)
      ret.addAll (aScenario.getValidateWithXmlSchema ().getResource ());
    for (final ValidateWithSchematronType aSchematron : aScenario.getValidateWithSchematron ())
      ret.add (aSchematron.getResource ());
    return ret;
  }

  /**
   * @return The repository the resource is resolved in: the one it names, or the only declared one when it names none.
   *         <code>null</code> if the resource has an absolute location, names an undeclared repository, or names none
   *         while not exactly one is declared.
   */
  public static @Nullable RepositoryType findRepository (@NonNull final Scenarios aScenarios,
                                                         @NonNull final ResourceType aResource)
  {
    ValueEnforcer.notNull (aScenarios, "Scenarios");
    ValueEnforcer.notNull (aResource, "Resource");
    if (StringHelper.isNotEmpty (aResource.getAbsoluteLocation ()) || aScenarios.getRepositories () == null)
      return null;
    final var aRepositories = aScenarios.getRepositories ().getRepository ();
    if (StringHelper.isEmpty (aResource.getRepository ()))
      return aRepositories.size () == 1 ? aRepositories.get (0) : null;
    return aRepositories.stream ()
                        .filter (x -> aResource.getRepository ().equals (x.getName ()))
                        .findFirst ()
                        .orElse (null);
  }
}
