package com.usac.jobseeker.ats.application.usecase.answerfile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.usecase.uploadanswerfile.UploadAnswerFileCommand;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** El comando compara el contenido del archivo y nunca lo imprime (BR-DATA-01). */
class UploadAnswerFileCommandTest {

  private final AccountId me = new AccountId(UUID.randomUUID());

  @Test
  void equalityCountsTheContentNotTheArrayReference() {
    var a = new UploadAnswerFileCommand(me, "c.pdf", new byte[] {1, 2});
    var same = new UploadAnswerFileCommand(me, "c.pdf", new byte[] {1, 2});

    assertThat(a)
        .isEqualTo(same)
        .hasSameHashCodeAs(same)
        .isEqualTo(a)
        .isNotEqualTo(new UploadAnswerFileCommand(me, "c.pdf", new byte[] {1, 3}))
        .isNotEqualTo(new UploadAnswerFileCommand(me, "otro.pdf", new byte[] {1, 2}))
        .isNotEqualTo(
            new UploadAnswerFileCommand(
                new AccountId(UUID.randomUUID()), "c.pdf", new byte[] {1, 2}))
        .isNotEqualTo("no es un comando");
  }

  @Test
  void toStringHasTheSizeButNotTheBytes() {
    var command = new UploadAnswerFileCommand(me, "secreto.pdf", new byte[] {9, 9, 9});

    assertThat(command.toString())
        .contains("bytes=3")
        .doesNotContain("secreto")
        .doesNotContain("9, 9");
  }

  @Test
  void aCommandNeedsACandidateAndContent() {
    assertThatThrownBy(() -> new UploadAnswerFileCommand(null, "c.pdf", new byte[1]))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new UploadAnswerFileCommand(me, "c.pdf", null))
        .isInstanceOf(NullPointerException.class);
  }
}
