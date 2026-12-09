package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ScreenRequestsTest {

  @Test
  void theCallerIsTheSubjectOfThePrincipal() {
    UUID id = UUID.randomUUID();

    assertThat(ScreenRequests.caller(() -> id.toString())).isEqualTo(new AccountId(id));
  }

  @Test
  void aWellFormedIdentifierIsRead() {
    UUID id = UUID.randomUUID();

    assertThat(ScreenRequests.uuidOrNotFound(id.toString())).isEqualTo(id);
  }

  @Test
  void aMalformedIdentifierDoesNotExist() {
    assertThatThrownBy(() -> ScreenRequests.uuidOrNotFound("no-es-un-uuid"))
        .isInstanceOf(NotFoundException.class);
  }
}
