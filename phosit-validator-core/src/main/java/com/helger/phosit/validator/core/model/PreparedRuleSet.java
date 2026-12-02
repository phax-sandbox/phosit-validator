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

import org.conformatron.api.model.rule.CTPreparedRuleSet;
import org.conformatron.api.model.validation.CTCompiledValidationArtifact;
import org.conformatron.api.model.validation.CTStandardValidationType;
import org.conformatron.api.model.validation.CTValidationArtifactReference;
import org.conformatron.api.model.validation.CTValidationType;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.enforce.ValueEnforcer;

/**
 * A compiled rule set, ready to be applied. Deliberately without value equality: it is the key of
 * the results.
 *
 * @author Andreas Schmitz
 */
@Immutable
public final class PreparedRuleSet implements CTPreparedRuleSet
{
  public static final String OUTPUT_FORMAT_SVRL = "SVRL";
  public static final String SCHEMATRON_PHASE_ALL = "#ALL";

  private final CTValidationArtifactReference m_aReference;
  private final CTValidationType m_aType;
  private final Object m_aCompilation;
  private final String m_sEngineVersion;
  private final String m_sTranspilerID;

  private PreparedRuleSet (@NonNull final CTValidationArtifactReference aReference,
                           @NonNull final CTValidationType aType,
                           @NonNull final Object aCompilation,
                           @Nullable final String sEngineVersion,
                           @Nullable final String sTranspilerID)
  {
    ValueEnforcer.notNull (aReference, "Reference");
    ValueEnforcer.notNull (aType, "Type");
    ValueEnforcer.notNull (aCompilation, "Compilation");
    m_aReference = aReference;
    m_aType = aType;
    m_aCompilation = aCompilation;
    m_sEngineVersion = sEngineVersion;
    m_sTranspilerID = sTranspilerID;
  }

  /**
   * @param aSchema
   *        the compiled <code>javax.xml.validation.Schema</code>
   */
  public static @NonNull PreparedRuleSet xsd (@NonNull final CTValidationArtifactReference aReference,
                                              @NonNull final Object aSchema)
  {
    return new PreparedRuleSet (aReference, CTStandardValidationType.XSD, aSchema, null, null);
  }

  /**
   * @param aReference
   *        the rule set
   * @param aType
   *        the Schematron kind
   * @param aExecutable
   *        the compiled Saxon <code>XsltExecutable</code>
   * @param sEngineVersion
   *        the XSLT processor version
   * @param sTranspilerID
   *        the Schematron processor, if known
   * @return the rule set
   */
  public static @NonNull PreparedRuleSet schematron (@NonNull final CTValidationArtifactReference aReference,
                                                     @NonNull final CTValidationType aType,
                                                     @NonNull final Object aExecutable,
                                                     @Nullable final String sEngineVersion,
                                                     @Nullable final String sTranspilerID)
  {
    return new PreparedRuleSet (aReference, aType, aExecutable, sEngineVersion, sTranspilerID);
  }

  private boolean _isXSD ()
  {
    return m_aType == CTStandardValidationType.XSD;
  }

  public @NonNull CTValidationType getEngineType ()
  {
    return m_aType;
  }

  public @Nullable String getEngineVersion ()
  {
    return m_sEngineVersion;
  }

  public @Nullable String getOutputFormatName ()
  {
    return _isXSD () ? null : OUTPUT_FORMAT_SVRL;
  }

  public @Nullable String getOutputFormatVersion ()
  {
    return null;
  }

  public @Nullable String getPhase ()
  {
    return _isXSD () ? null : SCHEMATRON_PHASE_ALL;
  }

  public @NonNull CTValidationArtifactReference getArtifactReference ()
  {
    return m_aReference;
  }

  /** @return The location of the rule set as declared. */
  public static @NonNull String getHref (@NonNull final CTPreparedRuleSet aRuleSet)
  {
    return aRuleSet.getArtifactReference ().getValidationArtifactReference ().toString ();
  }

  public @NonNull CTCompiledValidationArtifact <Object> getCompiledArtifact ()
  {
    return new CompiledArtifact (m_aType, m_aCompilation);
  }

  public @Nullable String getTranspilerID ()
  {
    return m_sTranspilerID;
  }

  private record CompiledArtifact (@NonNull CTValidationType type, @NonNull Object compilation) implements
                                  CTCompiledValidationArtifact <Object>
  {
    public CTValidationType getValidationType ()
    {
      return type;
    }

    public Object getCompilation ()
    {
      return compilation;
    }
  }
}
