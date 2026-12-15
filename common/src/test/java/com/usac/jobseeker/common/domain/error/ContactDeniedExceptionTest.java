package com.usac.jobseeker.common.domain.error;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ContactDeniedExceptionTest {

  @Test
  void itKeepsWhyTheContactWasDenied() {
    for (ContactDeniedException.Reason reason : ContactDeniedException.Reason.values()) {
      var denied = new ContactDeniedException(reason);

      assertThat(denied.reason()).isEqualTo(reason);
      assertThat(denied).hasMessageContaining(reason.name());
    }
  }
}
