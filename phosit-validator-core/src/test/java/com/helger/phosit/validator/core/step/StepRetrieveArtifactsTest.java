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
package com.helger.phosit.validator.core.step;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.conformatron.api.model.action.CTStepResult;
import org.conformatron.api.model.validation.CTResolvedValidationArtifact;
import org.conformatron.api.model.validation.CTStandardValidationType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.helger.collection.commons.ICommonsList;
import com.helger.phosit.validator.core.model.ArtifactReference;
import com.helger.phosit.validator.core.repo.ArtifactResolver;
import com.helger.phosit.validator.testdata.TestResources;

/**
 * Tests {@link StepRetrieveArtifacts} (step 5) including the repository confinement of
 * {@link ArtifactResolver}.
 */
public class StepRetrieveArtifactsTest
{

  private static final String DOCUMENT = "simple.xml";

  private static List <ArtifactReference> refs (final String... references)
  {
    return List.of (references).stream ().map (ArtifactReference::of).toList ();
  }

  @Test
  public void testRetrievesAllArtifacts ()
  {
    final StepResult <ICommonsList <CTResolvedValidationArtifact>> result = StepRetrieveArtifacts.execute (new ArtifactResolver (TestResources.Simple.REPOSITORY_URI,
                                                                                                                                 true),
                                                                                                           refs ("simple.xsd",
                                                                                                                 "simple.sch"),
                                                                                                           DOCUMENT);

    assertThat (result.isSuccess ()).isTrue ();
    assertThat (result.value ()).hasSize (2);
    assertThat (result.value ()).extracting ("validationType")
                                .containsExactly (CTStandardValidationType.XSD,
                                                  CTStandardValidationType.SCHEMATRON_SCHXSLT2_XSLT3);
    assertThat (result.value ().get (0).getContent ()).isNotEmpty ();
    assertThat (result.value ().get (0).isPrecompiled ()).isFalse ();
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsOnly (StepRetrieveArtifacts.CODE_ARTIFACTS_RETRIEVED);
  }

  @Test
  public void testPrecompiledXsltIsTypedAsSchematronXslt ()
  {
    final StepResult <ICommonsList <CTResolvedValidationArtifact>> result = StepRetrieveArtifacts.execute (new ArtifactResolver (TestResources.Simple.REPOSITORY_URI,
                                                                                                                                 true),
                                                                                                           refs ("simple.xsl"),
                                                                                                           DOCUMENT);

    assertThat (result.isSuccess ()).isTrue ();
    assertThat (result.value ().get (0).getValidationType ()).isEqualTo (CTStandardValidationType.SCHEMATRON_XSLT2);
  }

  @Test
  public void testMissingArtifactFailsTheStep ()
  {
    final StepResult <ICommonsList <CTResolvedValidationArtifact>> result = StepRetrieveArtifacts.execute (new ArtifactResolver (TestResources.Simple.REPOSITORY_URI,
                                                                                                                                 true),
                                                                                                           refs ("simple.sch",
                                                                                                                 "does-not-exist.sch"),
                                                                                                           DOCUMENT);

    assertThat (result.isSuccess ()).isFalse ();
    assertThat (result.status ()).isEqualTo (CTStepResult.FAILURE);
    // partial list: the resolvable artifact is still reported
    assertThat (result.value ()).hasSize (1);
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .contains (StepRetrieveArtifacts.CODE_ARTIFACT_MISSING);
    assertThat (result.detections ().containsAtLeastOneError ()).isTrue ();
  }

  @Test
  public void testReferenceEscapingTheRepositoryIsRejected ()
  {
    final StepResult <ICommonsList <CTResolvedValidationArtifact>> result = StepRetrieveArtifacts.execute (new ArtifactResolver (TestResources.Simple.REPOSITORY_URI,
                                                                                                                                 true),
                                                                                                           refs ("../scenarios.xml"),
                                                                                                           DOCUMENT);

    assertThat (result.isSuccess ()).isFalse ();
    assertThat (result.value ()).isEmpty ();
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsExactly (StepRetrieveArtifacts.CODE_ARTIFACT_ACCESS_DENIED);
  }

  @Test
  public void testAbsoluteReferenceOutsideRepositoryIsRejected ()
  {
    final StepResult <ICommonsList <CTResolvedValidationArtifact>> result = StepRetrieveArtifacts.execute (new ArtifactResolver (TestResources.Simple.REPOSITORY_URI,
                                                                                                                                 true),
                                                                                                           refs ("file:///etc/passwd"),
                                                                                                           DOCUMENT);

    assertThat (result.isSuccess ()).isFalse ();
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsExactly (StepRetrieveArtifacts.CODE_ARTIFACT_ACCESS_DENIED);
  }

  @Test
  public void testUnknownArtifactTypeIsCorrupt ()
  {
    final StepResult <ICommonsList <CTResolvedValidationArtifact>> result = StepRetrieveArtifacts.execute (new ArtifactResolver (TestResources.Simple.REPOSITORY_URI,
                                                                                                                                 true),
                                                                                                           refs ("some.txt"),
                                                                                                           DOCUMENT);

    assertThat (result.isSuccess ()).isFalse ();
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsExactly (StepRetrieveArtifacts.CODE_ARTIFACT_CORRUPT);
  }

  @Test
  public void testResolverRequiresAbsoluteRepository ()
  {
    assertThrows (IllegalArgumentException.class, () -> new ArtifactResolver (URI.create ("relative/path/")));
  }

  @Test
  public void testResolverAcceptsEmptyAuthorityFileUris (@TempDir final Path tempDir) throws IOException
  {
    // Path.toUri() produces file:///C:/... (empty authority); URI.resolve drops it (file:/C:/...) —
    // the
    // containment check must compare components, not string prefixes (Windows regression from the
    // E2E run).
    // The repository is built here instead of reusing the test data, which is not necessarily an
    // unpacked
    // directory.
    final Path repositoryPath = Files.createDirectory (tempDir.resolve ("repository"));
    Files.writeString (repositoryPath.resolve ("simple.xsd"), "<xs:schema/>");
    Files.writeString (tempDir.resolve ("scenarios.xml"), "<scenarios/>");

    final StepResult <ICommonsList <CTResolvedValidationArtifact>> result = StepRetrieveArtifacts.execute (new ArtifactResolver (repositoryPath.toUri ()),
                                                                                                           refs ("simple.xsd"),
                                                                                                           DOCUMENT);

    assertThat (result.isSuccess ()).isTrue ();
    assertThat (result.value ()).hasSize (1);
    // and the confinement still works with that URI form
    assertThat (StepRetrieveArtifacts.execute (new ArtifactResolver (repositoryPath.toUri ()),
                                               refs ("../scenarios.xml"),
                                               DOCUMENT).detections ().getAll ()).extracting ("code")
                                                                                 .containsExactly (StepRetrieveArtifacts.CODE_ARTIFACT_ACCESS_DENIED);
  }

  @Test
  public void testRepositoryInsideAJarIsRejectedByDefault ()
  {
    // reaching into an archive has to be enabled explicitly, so the reference does not resolve at
    // all

    final StepResult <ICommonsList <CTResolvedValidationArtifact>> result = StepRetrieveArtifacts.execute (new ArtifactResolver (TestResources.getJarRepository ()),
                                                                                                           refs ("simple.xsd"),
                                                                                                           DOCUMENT);

    assertThat (result.isSuccess ()).isFalse ();
    assertThat (result.value ()).isEmpty ();
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsExactly (StepRetrieveArtifacts.CODE_ARTIFACT_ACCESS_DENIED);
    // and an absolute reference in archive form is no way around it either
    assertThat (StepRetrieveArtifacts.execute (new ArtifactResolver (TestResources.getJarRepository ()),
                                               refs (TestResources.getJarRepository () + "simple.xsd"),
                                               DOCUMENT).detections ().getAll ()).extracting ("code")
                                                                                 .containsExactly (StepRetrieveArtifacts.CODE_ARTIFACT_ACCESS_DENIED);
  }

  @Test
  public void testRepositoryInsideAJarIsResolved ()
  {
    // "jar:file:/some.jar!/dir/" is an opaque URI, so the entry path behind the separator has to be
    // resolved
    // separately - a plain URI.resolve() would hand back the bare reference

    final StepResult <ICommonsList <CTResolvedValidationArtifact>> result = StepRetrieveArtifacts.execute (new ArtifactResolver (TestResources.getJarRepository (),
                                                                                                                                 true),
                                                                                                           refs ("simple.xsd",
                                                                                                                 "simple.sch"),
                                                                                                           DOCUMENT);

    assertThat (result.isSuccess ()).isTrue ();
    assertThat (result.value ()).hasSize (2);
    assertThat (result.value ().get (0).getContent ()).isNotEmpty ();
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsOnly (StepRetrieveArtifacts.CODE_ARTIFACTS_RETRIEVED);
  }

  @Test
  public void testReferenceEscapingTheJarRepositoryIsRejected ()
  {
    // scenarios.xml exists in that jar, but one entry above the repository - and an absolute
    // reference never
    // addresses the archive
    final StepResult <ICommonsList <CTResolvedValidationArtifact>> result = StepRetrieveArtifacts.execute (new ArtifactResolver (TestResources.getJarRepository (),
                                                                                                                                 true),
                                                                                                           refs ("../scenarios.xml",
                                                                                                                 "file:///etc/passwd"),
                                                                                                           DOCUMENT);

    assertThat (result.isSuccess ()).isFalse ();
    assertThat (result.value ()).isEmpty ();
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsOnly (StepRetrieveArtifacts.CODE_ARTIFACT_ACCESS_DENIED);
  }

  @Test
  public void testMissingArtifactInAJarFailsTheStep ()
  {
    final StepResult <ICommonsList <CTResolvedValidationArtifact>> result = StepRetrieveArtifacts.execute (new ArtifactResolver (TestResources.getJarRepository (),
                                                                                                                                 true),
                                                                                                           refs ("does-not-exist.xsd"),
                                                                                                           DOCUMENT);

    assertThat (result.isSuccess ()).isFalse ();
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsExactly (StepRetrieveArtifacts.CODE_ARTIFACT_MISSING);
  }
}
