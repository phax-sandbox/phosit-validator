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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.InputStream;

import org.conformatron.api.model.action.CTStepResult;
import org.conformatron.api.model.detection.CTStandardSeverity;
import org.conformatron.api.model.source.CTReadResource;
import org.conformatron.api.model.source.CTResource;
import org.conformatron.api.model.validation.CTSyntax;
import org.junit.jupiter.api.Test;

import com.helger.phosit.validator.core.model.ParsedXmlSource;
import com.helger.phosit.validator.core.model.ReadResource;

/**
 * Tests the first action built against the conformatron-api (step 2, {@code parse-document}).
 *
 * @author Andreas Schmitz
 */
public class StepParseDocumentTest
{

  private static final String WELLFORMED = "<?xml version=\"1.0\"?><doc><child>content</child></doc>";

  private static final String NOT_WELLFORMED = "<?xml version=\"1.0\"?><doc><child>content</doc>";

  @Test
  public void testParseWellformed () throws IOException
  {
    final ReadResource readRes = ReadResource.utf8 ("test.xml", WELLFORMED);
    assertNotNull (readRes);

    final StepResult <ParsedXmlSource> result = StepParseDocument.execute (readRes);

    assertThat (result.isSuccess ()).isTrue ();
    assertThat (result.status ()).isSameAs (CTStepResult.SUCCESS);
    assertThat (result.value ()).isNotNull ();
    assertThat (result.value ().getAsDom ()).isNotNull ();
    assertThat (result.value ().getAsDom ().getDocumentElement ().getLocalName ()).isEqualTo ("doc");
    assertThat (result.value ().getParsedContent ()).isSameAs (result.value ().getAsDom ());
    assertThat (result.value ().isParsed ()).isTrue ();
    assertThat (result.value ().getSource ().getName ()).isEqualTo ("test.xml");
    assertThat (result.value ().getDetectedSyntax ()).isEqualTo (CTSyntax.XML);
    assertThat (result.detections ().getCount ()).isEqualTo (1);
    assertThat (result.detections ().getWorstSeverity ()).isEqualTo (CTStandardSeverity.NONE);
    assertThat (result.detections ().getAll ().get (0).getCode ()).isEqualTo (StepParseDocument.CODE_DOCUMENT_PARSED);
  }

  @Test
  public void testParseNotWellformed () throws IOException
  {
    final ReadResource readRes = ReadResource.utf8 ("broken.xml", NOT_WELLFORMED);
    assertNotNull (readRes);

    final StepResult <ParsedXmlSource> result = StepParseDocument.execute (readRes);

    assertThat (result.isSuccess ()).isFalse ();
    assertThat (result.status ()).isEqualTo (CTStepResult.FAILURE);
    // spec output path 2: source identity retained (bytes + hash), only the parsed content is
    // absent
    assertThat (result.value ()).isNotNull ();
    assertThat (result.value ().isParsed ()).isFalse ();
    assertThat (result.value ().getAsDom ()).isNull ();
    assertThat (result.detections ().containsAtLeastOneError ()).isTrue ();
    assertThat (result.detections ().getWorstSeverity ()).isEqualTo (CTStandardSeverity.ERROR);
    assertThat (result.detections ().getAll ()).allSatisfy (detection -> {
      assertThat (detection.getCode ()).isEqualTo (StepParseDocument.CODE_NOT_WELLFORMED);
      assertThat (detection.getLocation ().getResourceId ()).isEqualTo ("broken.xml");
      assertThat (detection.getLocation ().hasLineNumber ()).isTrue ();
    });
  }

  @Test
  public void testNullInput ()
  {
    assertThrows (NullPointerException.class, () -> StepParseDocument.execute (null));
  }

  @Test
  public void testReadError ()
  {
    final ReadResource content = ReadResource.utf8 ("unreadable.xml", "<root/>");
    final StepResult <ParsedXmlSource> result = StepParseDocument.execute (new CTReadResource ()
    {
      public CTResource getSource ()
      {
        return content;
      }

      public InputStream getSourceStream () throws IOException
      {
        throw new IOException ("Stream is gone");
      }

      public String getHashAlgorithmName ()
      {
        return ReadResource.HASH_ALGORITHM_NAME;
      }

      public byte [] getHashBytes ()
      {
        return new byte [0];
      }
    });

    assertThat (result.isSuccess ()).isFalse ();
    assertThat (result.detections ().getAll ()).extracting ("code")
                                               .containsExactly (StepParseDocument.CODE_SOURCE_READ_ERROR);
    assertThat (result.detections ().getAll ().get (0).getLinkedException ()).isInstanceOf (IOException.class);
  }
}
