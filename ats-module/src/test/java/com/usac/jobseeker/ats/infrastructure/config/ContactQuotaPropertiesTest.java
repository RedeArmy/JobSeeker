package com.usac.jobseeker.ats.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.ContactQuotaPolicy;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class ContactQuotaPropertiesTest {

  // BR-MSG-06: cada valor configurado llega a su lugar en la política.
  @Test
  void thePropertiesBecomeThePolicy() {
    var policy = new ContactQuotaProperties(30, 5, 10, 0, Duration.ofHours(24)).policy();

    assertThat(policy.company()).isEqualTo(new ContactQuotaPolicy.Limit(30, 5));
    assertThat(policy.independent()).isEqualTo(new ContactQuotaPolicy.Limit(10, 0));
    assertThat(policy.window()).isEqualTo(Duration.ofHours(24));
  }
}
