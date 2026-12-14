package com.usac.jobseeker.cv.infrastructure.adapter.out.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuthEmployerDirectoryTest {

  @Test
  void asksAuthForTheCompanyOfTheNameAndPassesTheAnswerThrough() {
    UUID acme = UUID.randomUUID();
    var directory =
        new AuthEmployerDirectory(
            name -> "Acme".equals(name) ? Optional.of(acme) : Optional.empty());

    assertThat(directory.companyOf("Acme")).contains(acme);
    assertThat(directory.companyOf("Otra")).isEmpty();
  }
}
