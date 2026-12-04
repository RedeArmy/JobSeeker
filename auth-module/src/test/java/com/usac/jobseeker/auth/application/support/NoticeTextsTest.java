package com.usac.jobseeker.auth.application.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.domain.model.NoticeType;
import org.junit.jupiter.api.Test;

/** Cada aviso necesita su frase: un tipo nuevo sin ella rompe esta prueba, no el envío. */
class NoticeTextsTest {

  @Test
  void everyNoticeTypeHasASubjectAndASentenceWithoutLineBreaks() {
    for (NoticeType type : NoticeType.values()) {
      var text = NoticeTexts.of(type);

      assertThat(text).as(type.name()).isNotNull();
      assertThat(text.subject()).as(type.name()).isNotBlank().doesNotContain("\n");
      assertThat(text.sentence()).as(type.name()).isNotBlank();
    }
  }
}
