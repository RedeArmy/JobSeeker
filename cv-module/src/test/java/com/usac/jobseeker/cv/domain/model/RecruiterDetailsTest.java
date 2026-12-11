package com.usac.jobseeker.cv.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** BR-ACCT-07: empresa y especialización, opcionales, acotadas y sin repeticiones. */
class RecruiterDetailsTest {

  private static List<String> codes(String company, List<String> areas) {
    ValidationFailedException failure =
        org.junit.jupiter.api.Assertions.assertThrows(
            ValidationFailedException.class, () -> RecruiterDetails.of(company, areas));
    return failure.violations().stream().map(FieldViolation::code).toList();
  }

  @Test
  void bothFieldsAreOptional() {
    assertThat(RecruiterDetails.of(null, null)).isEqualTo(RecruiterDetails.EMPTY);
    assertThat(RecruiterDetails.of("   ", List.of("  ", ""))).isEqualTo(RecruiterDetails.EMPTY);
  }

  @Test
  void valuesAreTrimmedAndBlankAreasAreDropped() {
    RecruiterDetails details = RecruiterDetails.of("  Acme  ", List.of(" Tech ", "", "Finanzas"));

    assertThat(details.company()).isEqualTo("Acme");
    assertThat(details.specializations()).containsExactly("Tech", "Finanzas");
  }

  @Test
  void aRepeatedAreaIsRejectedIgnoringCase() {
    assertThat(codes(null, List.of("Tech", "tech"))).containsExactly("DUPLICATE");
  }

  @Test
  void theLimitsAreEnforcedAndAllViolationsAreReportedTogether() {
    List<String> nine = new ArrayList<>();
    for (int i = 0; i < 9; i++) {
      nine.add("área " + i);
    }
    assertThat(codes("x".repeat(121), nine)).containsExactlyInAnyOrder("TOO_LONG", "TOO_MANY");
    assertThat(codes(null, List.of("y".repeat(41)))).containsExactly("TOO_LONG");
    assertThat(RecruiterDetails.of("x".repeat(120), nine.subList(0, 8)).specializations())
        .hasSize(8);
  }

  @Test
  void aLineBreakInsideAFieldIsRejected() {
    assertThat(codes("Acme\nCorp", List.of())).isNotEmpty();
  }

  @Test
  void aProfileStartsAtVersionOneAndEditingIncrementsIt() {
    var account = new com.usac.jobseeker.common.domain.model.AccountId(java.util.UUID.randomUUID());
    var now = java.time.Instant.parse("2026-12-11T10:00:00Z");
    RecruiterProfile created =
        RecruiterProfile.create(java.util.UUID.randomUUID(), account, RecruiterDetails.EMPTY, now);

    RecruiterProfile edited =
        created.edit(RecruiterDetails.of("Acme", List.of()), now.plusSeconds(1));

    assertThat(created.version()).isEqualTo(1);
    assertThat(edited.version()).isEqualTo(2);
    assertThat(edited.id()).isEqualTo(created.id());
    var input1 = created.id();
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> new RecruiterProfile(input1, account, RecruiterDetails.EMPTY, 0, now))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
