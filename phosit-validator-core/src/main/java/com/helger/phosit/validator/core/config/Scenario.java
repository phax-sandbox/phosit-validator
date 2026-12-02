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
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import javax.xml.namespace.QName;

import org.conformatron.api.model.detection.CTStandardSeverity;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.string.StringImplode;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsLinkedHashMap;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsOrderedMap;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.jaxb.GenericJAXBMarshaller;
import com.helger.phosit.validator.core.repo.ContentRepository;
import com.helger.phosit.validator.core.repo.EResolvingMode;
import com.helger.phosit.validator.core.repo.UriHelper;
import com.helger.phosit.validator.scenario.ScenarioHelper;
import com.helger.phosit.validator.scenario.convert.ScenarioConverter;
import com.helger.phosit.validator.scenario.v2.Scenario2Marshaller;
import com.helger.phosit.validator.scenario.v2.ScenarioType;
import com.helger.phosit.validator.scenario.v3.AbstractScenarioType;
import com.helger.phosit.validator.scenario.v3.CustomErrorLevelType;
import com.helger.phosit.validator.scenario.v3.DescriptionType;
import com.helger.phosit.validator.scenario.v3.NamespaceType;
import com.helger.phosit.validator.scenario.v3.ObjectFactory;
import com.helger.phosit.validator.scenario.v3.ResourceType;
import com.helger.phosit.validator.scenario.v3.Scenario3Marshaller;
import com.helger.phosit.validator.scenario.v3.ScenarioXmlType;
import com.helger.phosit.validator.scenario.v3.ValidateWithSchematronType;
import com.helger.phosit.validator.scenario.v3.ValidateWithXmlSchemaType;

import net.sf.saxon.s9api.SaxonApiException;
import net.sf.saxon.s9api.XPathExecutable;
import net.sf.saxon.s9api.XPathSelector;
import net.sf.saxon.s9api.XdmNode;

/**
 * A scenario as the engine runs it: its declaration, its repositories and the compiled match
 * expression. A scenario without match expression applies unconditionally. The validation artifacts
 * are only resolved and compiled while a document is validated, so that a broken artifact shows up
 * in the report.
 *
 * @author Andreas Penski
 * @author Andreas Schmitz
 */
@Immutable
public final class Scenario
{
  private final ScenarioXmlType m_aDeclaration;
  private final byte [] m_aDeclarationXML;
  private final ContentRepository m_aRepository;
  private final Map <String, ContentRepository> m_aRepositories;
  private final XPathExecutable m_aMatch;
  private final String m_sDefinitionFile;

  /**
   * @param aDeclaration
   *        the declaration in the version independent model
   * @param aDeclarationXML
   *        the declaration as the configuration wrote it, embedded into the report
   * @param aRepository
   *        the repository of resources naming none
   * @param aRepositories
   *        the declared repositories by name
   * @param sDefinitionFile
   *        where the scenario was read from
   * @throws IllegalStateException
   *         if the match expression does not compile
   */
  public Scenario (@NonNull final ScenarioXmlType aDeclaration,
                   final byte @Nullable [] aDeclarationXML,
                   @NonNull final ContentRepository aRepository,
                   @NonNull final Map <String, ContentRepository> aRepositories,
                   @Nullable final String sDefinitionFile)
  {
    ValueEnforcer.notNull (aDeclaration, "Declaration");
    ValueEnforcer.notNull (aRepository, "Repository");
    m_aDeclaration = aDeclaration;
    m_aDeclarationXML = aDeclarationXML;
    m_aRepository = aRepository;
    m_aRepositories = Map.copyOf (aRepositories);
    m_sDefinitionFile = sDefinitionFile;
    final String sMatch = aDeclaration.getMatch ();
    m_aMatch = sMatch == null || sMatch.isBlank () ? null
                                                   : ContentRepository.createXPath (sMatch,
                                                                                    getNamespaces (aDeclaration));
  }

  /** @return The prefix to namespace URI mapping of the XPath expressions. */
  public static @NonNull Map <String, String> getNamespaces (@NonNull final ScenarioXmlType aDeclaration)
  {
    return aDeclaration.getNamespace ()
                       .stream ()
                       .collect (Collectors.toMap (NamespaceType::getPrefix, x -> x.getValue ().trim ()));
  }

  static byte @NonNull [] getAsBytes (@NonNull final ScenarioType aScenario)
  {
    return _marshal (ScenarioType.class, new QName (Scenario2Marshaller.NAMESPACE_URI, "scenario"), aScenario);
  }

  static byte @NonNull [] getAsBytes (@NonNull final ScenarioXmlType aScenario)
  {
    // The declared type is the abstract one, as in the configuration
    return _marshal (AbstractScenarioType.class,
                     new QName (Scenario3Marshaller.NAMESPACE_URI, "scenarioXml"),
                     aScenario);
  }

  private static <T> byte @NonNull [] _marshal (@NonNull final Class <T> aClass,
                                                @NonNull final QName aElement,
                                                @NonNull final T aObject)
  {
    final byte [] ret = new GenericJAXBMarshaller <> (aClass, aElement).getAsBytes (aObject);
    if (ret == null)
      throw new IllegalStateException ("Can not serialize the selected scenario");
    return ret;
  }

  /**
   * A file URI in the spelling of {@link java.nio.file.Path#toUri()}, so that URIs compare as
   * strings.
   */
  private static @NonNull URI _canonical (@NonNull final URI aURI)
  {
    if (!"file".equalsIgnoreCase (aURI.getScheme ()) || aURI.getPath () == null)
      return aURI;
    final URI ret = Paths.get (aURI).toUri ();
    return aURI.getPath ().endsWith ("/") && !ret.toASCIIString ().endsWith ("/") ? URI.create (ret.toASCIIString () +
                                                                                                "/") : ret;
  }

  private static @NonNull URI _commonParent (@NonNull final List <URI> aArtifacts, final boolean bResolveInArchive)
  {
    URI ret = _canonical (UriHelper.resolve (aArtifacts.get (0), ".", bResolveInArchive));
    for (final URI aArtifact : aArtifacts)
      while (ret.isAbsolute () && !aArtifact.toASCIIString ().startsWith (ret.toASCIIString ()))
      {
        final URI aUp = _canonical (UriHelper.resolve (ret, "..", bResolveInArchive));
        if (aUp.toASCIIString ().equals (ret.toASCIIString ()))
          return URI.create ("");
        ret = aUp;
      }
    return ret;
  }

  /**
   * A scenario assembled at runtime from validation artifacts: XML Schemas (<code>.xsd</code>),
   * Schematrons (<code>.sch</code>) and precompiled Schematron XSLTs (<code>.xsl</code>,
   * <code>.xslt</code>). It applies unconditionally.
   *
   * @param aArtifacts
   *        the artifacts, applied in this order
   * @param aRepository
   *        the artifact repository, or <code>null</code> for the common parent directory of the
   *        artifacts
   * @param bResolveInArchive
   *        <code>true</code> if the artifacts live inside an archive
   * @return the scenario
   * @throws IllegalArgumentException
   *         if no repository can be derived, an artifact lies outside of it, or has an unsupported
   *         kind
   */
  public static @NonNull Scenario adHoc (@NonNull @Nonempty final List <URI> aArtifacts,
                                         @Nullable final URI aRepository,
                                         final boolean bResolveInArchive)
  {
    // Not List.contains (null): the immutable lists of List.of refuse that question with an
    // exception
    if (aArtifacts == null || aArtifacts.isEmpty () || aArtifacts.stream ().anyMatch (Objects::isNull))
      throw new IllegalArgumentException ("At least one artifact is required");
    final List <URI> aCanonical = aArtifacts.stream ().map (Scenario::_canonical).toList ();
    final URI aBase = aRepository != null ? _canonical (aRepository) : _commonParent (aCanonical, bResolveInArchive);
    if (!aBase.isAbsolute ())
      throw new IllegalArgumentException ("Can not derive an artifact repository from " +
                                          aArtifacts +
                                          (aArtifacts.stream ().anyMatch (UriHelper::isArchiveUri)
                                                                                                   ? ", because resolving inside an archive is not enabled"
                                                                                                   : ""));
    final String sRoot = aBase.toASCIIString ().endsWith ("/") ? aBase.toASCIIString () : aBase.toASCIIString () + "/";

    final ScenarioXmlType aDeclaration = new ScenarioXmlType ();
    final ValidateWithXmlSchemaType aSchemas = new ValidateWithXmlSchemaType ();
    final ICommonsList <String> aNames = new CommonsArrayList <> ();
    for (final URI aArtifact : aCanonical)
    {
      if (!aArtifact.toASCIIString ().startsWith (sRoot))
        throw new IllegalArgumentException ("The artifact '" +
                                            aArtifact +
                                            "' lies outside the repository '" +
                                            aBase +
                                            "'");
      final String sReference = aArtifact.toASCIIString ().substring (sRoot.length ());
      final String sName = sReference.substring (sReference.lastIndexOf ('/') + 1);
      aNames.add (sName);
      final ResourceType aResource = new ResourceType ();
      aResource.setName (sName);
      aResource.setLocation (sReference);
      final String sLower = sName.toLowerCase (Locale.ROOT);
      if (sLower.endsWith (".xsd"))
        aSchemas.addResource (aResource);
      else
        if (sLower.endsWith (".sch") || sLower.endsWith (".xsl") || sLower.endsWith (".xslt"))
        {
          final ValidateWithSchematronType aSchematron = new ValidateWithSchematronType ();
          aSchematron.setResource (aResource);
          aDeclaration.addValidateWithSchematron (aSchematron);
        }
        else
          throw new IllegalArgumentException ("Unsupported artifact '" +
                                              sName +
                                              "': expected .xsd, .sch, .xsl or .xslt");
    }
    final String sName = StringImplode.getImploded (", ", aNames);
    aDeclaration.setName (sName);
    final DescriptionType aDescription = new DescriptionType ();
    aDescription.getContent ().add (new ObjectFactory ().createDescriptionTypeP ("Ad hoc validation against " + sName));
    aDeclaration.setDescription (aDescription);
    if (!aSchemas.getResource ().isEmpty ())
      aDeclaration.setValidateWithXmlSchema (aSchemas);

    // Version 2 is the format every consumer of a report reads
    return new Scenario (aDeclaration,
                         getAsBytes (ScenarioConverter.toVersion2 (aDeclaration, new ErrorList ())),
                         new ContentRepository (aBase, EResolvingMode.STRICT_RELATIVE, bResolveInArchive),
                         Map.of (),
                         null);
  }

  public @NonNull String getName ()
  {
    return m_aDeclaration.getName ();
  }

  /** @return The declaration. Must not be modified. */
  public @NonNull ScenarioXmlType getDeclaration ()
  {
    return m_aDeclaration;
  }

  public byte @Nullable [] getDeclarationXML ()
  {
    return m_aDeclarationXML == null ? null : m_aDeclarationXML.clone ();
  }

  /** @return The declared coordinate, or <code>null</code>. */
  public @Nullable String getDeclaredID ()
  {
    return ScenarioHelper.getCoordinateID (m_aDeclaration);
  }

  public @NonNull ContentRepository getRepository ()
  {
    return m_aRepository;
  }

  /**
   * @return The repository of a resource naming this repository.
   * @throws IllegalStateException
   *         if the configuration does not declare it
   */
  public @NonNull ContentRepository getRepository (@Nullable final String sName)
  {
    if (sName == null)
      return m_aRepository;
    final ContentRepository ret = m_aRepositories.get (sName);
    if (ret == null)
      throw new IllegalStateException ("The scenario '" +
                                       getName () +
                                       "' resolves an artifact in the repository '" +
                                       sName +
                                       "', which its configuration does not declare");
    return ret;
  }

  public @Nullable String getDefinitionFile ()
  {
    return m_sDefinitionFile;
  }

  public boolean isUnconditional ()
  {
    return m_aMatch == null;
  }

  /**
   * @return <code>true</code> if the scenario applies to the document
   * @throws SaxonApiException
   *         if the match expression can not be evaluated over this document, which is not the same
   *         as "does not apply"
   */
  public boolean matches (@NonNull final XdmNode aDocument) throws SaxonApiException
  {
    if (m_aMatch == null)
      return true;
    final XPathSelector aSelector = m_aMatch.load ();
    aSelector.setContextItem (aDocument);
    return aSelector.effectiveBooleanValue ();
  }

  /** @return The <code>customLevel</code> severity overrides, rule ID to severity. */
  @ReturnsMutableCopy
  public @NonNull ICommonsOrderedMap <String, CTStandardSeverity> getSeverityOverrides ()
  {
    final ICommonsOrderedMap <String, CTStandardSeverity> ret = new CommonsLinkedHashMap <> ();
    for (final ValidateWithSchematronType aSchematron : m_aDeclaration.getValidateWithSchematron ())
      for (final CustomErrorLevelType aLevel : aSchematron.getCustomLevel ())
      {
        final CTStandardSeverity eSeverity = switch (aLevel.getLevel ())
        {
          case ERROR -> CTStandardSeverity.ERROR;
          case WARNING -> CTStandardSeverity.WARNING;
          case INFORMATION -> CTStandardSeverity.NONE;
        };
        for (final String sRule : aLevel.getRules ())
          ret.put (sRule, eSeverity);
      }
    return ret;
  }

  @Override
  public String toString ()
  {
    return "Scenario[" + getName () + (isUnconditional () ? ", unconditional" : "") + "]";
  }
}
