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
package com.helger.phosit.validator.core.model;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;

import org.conformatron.api.model.detection.CTDetection;
import org.conformatron.api.model.detection.CTStandardSeverity;
import org.conformatron.api.model.detection.CTSeverity;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.collection.commons.CommonsLinkedHashMap;
import com.helger.collection.commons.ICommonsOrderedMap;

/**
 * A single finding or status statement of a run. Beyond the {@link CTDetection} contract it carries
 * what the report states about a subject (a scenario, an artifact, a conformance target).
 *
 * @author Andreas Schmitz
 */
@Immutable
public final class Detection implements CTDetection
{
  /** Report attribute naming the scenario a detection is about */
  public static final String ATTR_SCENARIO_ID = "scenario-id";
  /** Report attribute naming the validation artifact a detection is about */
  public static final String ATTR_ARTIFACT_ID = "artifact-id";
  /** Report attribute naming the conformance target a detection is about */
  public static final String ATTR_TARGET_ID = "target-id";
  /** Report attribute carrying the kind of a validation artifact */
  public static final String ATTR_ARTIFACT_TYPE = "artifact-type";
  /** Report attribute carrying a conformance verdict */
  public static final String ATTR_CONFORMANCE = "conformance";
  /** Report attribute carrying the decision for the whole run */
  public static final String ATTR_DECISION = "decision";

  /** Builder of a {@link Detection}. */
  public static final class Builder
  {
    private final CTSeverity m_aSeverity;
    private final String m_sCode;
    private final DetectionLocation m_aLocation;
    private final String m_sText;
    private Exception m_aException;
    private final ICommonsOrderedMap <String, String> m_aAttributes = new CommonsLinkedHashMap <> ();
    private final ICommonsOrderedMap <String, String> m_aLocationAttributes = new CommonsLinkedHashMap <> ();
    private byte [] m_aEmbeddedXML;
    private String m_sHash;

    private Builder (@NonNull final CTSeverity aSeverity,
                     @Nullable final String sCode,
                     @NonNull final DetectionLocation aLocation,
                     @Nullable final String sText)
    {
      m_aSeverity = aSeverity;
      m_sCode = sCode;
      m_aLocation = aLocation;
      m_sText = sText;
    }

    public @NonNull Builder exception (@Nullable final Exception ex)
    {
      m_aException = ex;
      return this;
    }

    /** Add a report attribute; a <code>null</code> value is ignored. */
    public @NonNull Builder attribute (@NonNull final String sName, @Nullable final String sValue)
    {
      if (sValue != null)
        m_aAttributes.put (sName, sValue);
      return this;
    }

    /** Add a report attribute of the location; a <code>null</code> value is ignored. */
    public @NonNull Builder locationAttribute (@NonNull final String sName, @Nullable final String sValue)
    {
      if (sValue != null)
        m_aLocationAttributes.put (sName, sValue);
      return this;
    }

    /** XML of the subject, embedded into the report. */
    public @NonNull Builder embedding (final byte @Nullable [] aXML)
    {
      m_aEmbeddedXML = aXML;
      return this;
    }

    /** SHA-512 of the subject */
    public @NonNull Builder hash (@Nullable final String sHash)
    {
      m_sHash = sHash;
      return this;
    }

    public @NonNull Detection build ()
    {
      return new Detection (this, m_aSeverity, null);
    }
  }

  private final OffsetDateTime m_aDateTime;
  private final CTSeverity m_aSeverity;
  private final CTSeverity m_aOriginalSeverity;
  private final Builder m_aData;

  private Detection (@NonNull final Builder aData,
                     @NonNull final CTSeverity aSeverity,
                     @Nullable final CTSeverity aOriginalSeverity)
  {
    m_aDateTime = OffsetDateTime.now (ZoneOffset.UTC);
    m_aData = aData;
    m_aSeverity = aSeverity;
    m_aOriginalSeverity = aOriginalSeverity;
  }

  public static @NonNull Builder builder (@NonNull final CTSeverity aSeverity,
                                          @Nullable final String sCode,
                                          @NonNull final DetectionLocation aLocation,
                                          @Nullable final String sText)
  {
    ValueEnforcer.notNull (aSeverity, "Severity");
    ValueEnforcer.notNull (aLocation, "Location");
    return new Builder (aSeverity, sCode, aLocation, sText);
  }

  public static @NonNull Builder error (@Nullable final String sCode,
                                        @Nullable final String sResourceID,
                                        @Nullable final String sText)
  {
    return builder (CTStandardSeverity.ERROR, sCode, DetectionLocation.of (sResourceID), sText);
  }

  public static @NonNull Builder info (@Nullable final String sCode,
                                       @Nullable final String sResourceID,
                                       @Nullable final String sText)
  {
    return builder (CTStandardSeverity.NONE, sCode, DetectionLocation.of (sResourceID), sText);
  }

  /** @return A copy with another severity that remembers the current one. */
  public @NonNull Detection withSeverity (@NonNull final CTSeverity aSeverity)
  {
    return new Detection (m_aData, aSeverity, m_aSeverity);
  }

  public @NonNull OffsetDateTime getDateTimeUTC ()
  {
    return m_aDateTime;
  }

  public @NonNull CTSeverity getSeverity ()
  {
    return m_aSeverity;
  }

  /** @return The severity the rule declared, if a scenario overrode it. */
  public @Nullable CTSeverity getOriginalSeverity ()
  {
    return m_aOriginalSeverity;
  }

  public @Nullable String getID ()
  {
    return null;
  }

  public @Nullable String getCode ()
  {
    return m_aData.m_sCode;
  }

  public @Nullable String getField ()
  {
    return null;
  }

  public @NonNull DetectionLocation getLocation ()
  {
    return m_aData.m_aLocation;
  }

  public @Nullable DetectionText getText ()
  {
    return m_aData.m_sText == null ? null : new DetectionText (m_aData.m_sText);
  }

  public @Nullable DetectionText getSummary ()
  {
    return null;
  }

  public @Nullable Exception getLinkedException ()
  {
    return m_aData.m_aException;
  }

  @ReturnsMutableCopy
  public @NonNull ICommonsOrderedMap <String, String> getAttributes ()
  {
    return m_aData.m_aAttributes.getClone ();
  }

  @ReturnsMutableCopy
  public @NonNull Map <String, String> getLocationAttributes ()
  {
    return m_aData.m_aLocationAttributes.getClone ();
  }

  public byte @Nullable [] getEmbeddedXML ()
  {
    return m_aData.m_aEmbeddedXML == null ? null : m_aData.m_aEmbeddedXML.clone ();
  }

  public @Nullable String getHash ()
  {
    return m_aData.m_sHash;
  }

  @Override
  public String toString ()
  {
    return m_aSeverity.getID () + " " + getCode () + ": " + m_aData.m_sText;
  }
}
