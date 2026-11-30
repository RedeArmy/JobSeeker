package com.usac.jobseeker.common.domain.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Un identificador ilegible o ausente se trata como inexistente. */
class IdentifierRulesTest {

  @Test
  void aReadableUuidIsReturnedAndAnythingElseDoesNotExist() {
    UUID id = UUID.randomUUID();

    assertThat(IdentifierRules.uuidOrNotFound(id.toString())).isEqualTo(id);
    assertThatThrownBy(() -> IdentifierRules.uuidOrNotFound("x"))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> IdentifierRules.uuidOrNotFound(null))
        .isInstanceOf(NotFoundException.class);
  }
}
