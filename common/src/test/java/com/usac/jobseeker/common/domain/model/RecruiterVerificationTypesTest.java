package com.usac.jobseeker.common.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Los valores compartidos de la verificación: sus nombres viajan por la API y la base. */
class RecruiterVerificationTypesTest {

  @Test
  void theBadgeNamesAreTheOnesTheApiPublishes() {
    assertThat(RecruiterBadge.values())
        .extracting(Enum::name)
        .containsExactly("NONE", "COMPANY", "INDEPENDENT");
    assertThat(RecruiterBadge.valueOf("COMPANY")).isEqualTo(RecruiterBadge.COMPANY);
  }

  @Test
  void theMethodNamesAreTheOnesStoredInTheDatabase() {
    assertThat(VerificationMethod.values())
        .extracting(Enum::name)
        .containsExactly("OPERATOR", "CORPORATE_EMAIL", "ENDORSEMENT", "INDEPENDENT_OPERATOR");
    assertThat(VerificationMethod.valueOf("ENDORSEMENT")).isEqualTo(VerificationMethod.ENDORSEMENT);
  }
}
