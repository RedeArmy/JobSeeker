package com.usac.jobseeker.auth.application.support;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RecruiterEmailComposerTest {

  @Test
  void theEmailCarriesTheLinkTheValidityAndNothingElse() {
    var composer =
        new RecruiterEmailComposer(
            "https://jobseeker.example//", "/app/recruiter-verification/confirm");

    var message = composer.compose("ana@acme.com", "tok.en.firma", 24);

    assertThat(message.to()).isEqualTo("ana@acme.com");
    assertThat(message.subject()).startsWith("JobSeeker:");
    assertThat(message.body())
        .contains("https://jobseeker.example/app/recruiter-verification/confirm?t=tok.en.firma")
        .contains("24 horas")
        .doesNotContain("ana@acme.com");
    assertThat(composer.ready()).isTrue();
  }

  @Test
  void withoutAPublicUrlThereIsNoLinkAndItIsNotReady() {
    assertThat(new RecruiterEmailComposer("", "/x").ready()).isFalse();
    assertThat(new RecruiterEmailComposer(null, "/x").ready()).isFalse();
  }
}
