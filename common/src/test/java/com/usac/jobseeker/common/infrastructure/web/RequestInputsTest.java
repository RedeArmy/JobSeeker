package com.usac.jobseeker.common.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RequestInputsTest {

  @Test
  void theCallerIsTheAccountOfTheTokenSubject() {
    UUID subject = UUID.randomUUID();
    Principal principal = subject::toString;

    assertThat(RequestInputs.caller(principal)).isEqualTo(new AccountId(subject));
  }

  @Test
  void aWellFormedIdentifierIsParsedAndAMalformedOneDoesNotExist() {
    UUID id = UUID.randomUUID();

    assertThat(RequestInputs.uuidOrNotFound(id.toString())).isEqualTo(id);
    for (String raw : new String[] {"no-es-uuid", "", " "}) {
      assertThatThrownBy(() -> RequestInputs.uuidOrNotFound(raw))
          .isInstanceOf(NotFoundException.class);
    }
  }
}
