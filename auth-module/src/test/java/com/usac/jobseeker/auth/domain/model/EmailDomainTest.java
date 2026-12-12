package com.usac.jobseeker.auth.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** ADR-0024 enmienda 1: un dominio de empresa es un dominio real y nunca uno genérico. */
class EmailDomainTest {

  private static final Set<String> GENERIC = Set.of("gmail.com", "hotmail.com");

  private static String code(String raw) {
    return org.junit.jupiter.api.Assertions.assertThrows(
            ValidationFailedException.class, () -> EmailDomain.of(raw, GENERIC))
        .violations()
        .stream()
        .map(FieldViolation::code)
        .findFirst()
        .orElseThrow();
  }

  @Test
  void aDomainIsNormalisedToLowercaseWithoutSpaces() {
    assertThat(EmailDomain.of("  Acme.COM ", GENERIC).value()).isEqualTo("acme.com");
    assertThat(EmailDomain.of("mail.acme.co.gt", GENERIC).value()).isEqualTo("mail.acme.co.gt");
  }

  @Test
  void whatIsNotADomainIsInvalid() {
    for (String bad :
        new String[] {
          null,
          "",
          "acme",
          "@acme.com",
          "a@b.com",
          "-a.com",
          "a b.com",
          "acme..com",
          "a.com/",
          "x".repeat(260) + ".com"
        }) {
      assertThat(code(bad)).isEqualTo("INVALID");
    }
  }

  @Test
  void aGenericDomainIsNeverAccepted() {
    assertThat(code("GMAIL.com")).isEqualTo("GENERIC");
    assertThat(code("hotmail.com")).isEqualTo("GENERIC");
  }

  @Test
  void theDomainOfAnAddressIsWhatFollowsTheOnlyAt() {
    assertThat(EmailDomain.domainOf("ana@Acme.com")).contains("acme.com");
    for (String bad : new String[] {null, "", "sin-arroba", "@acme.com", "ana@", "a@b@acme.com"}) {
      assertThat(EmailDomain.domainOf(bad)).isEmpty();
    }
    assertThat(List.of(EmailDomain.MAX_LENGTH)).containsExactly(253);
  }
}
