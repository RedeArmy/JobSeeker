package com.usac.jobseeker.auth.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterBadge;
import com.usac.jobseeker.common.domain.model.VerificationMethod;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** ADR-0029 enmienda 1: las combinaciones válidas de clase, vía y quién concede. */
class VerificationBasisTest {

  private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");
  private final AccountId account = new AccountId(UUID.randomUUID());
  private final AccountId other = new AccountId(UUID.randomUUID());
  private final UUID company = UUID.randomUUID();

  @Test
  void theOperatorsBasisIsACompanyOneAndCanEndorse() {
    var basis = VerificationBasis.byOperator(account, other, NOW);

    assertThat(basis.kind()).isEqualTo(VerificationKind.COMPANY);
    assertThat(basis.method()).isEqualTo(VerificationMethod.OPERATOR);
    assertThat(basis.canEndorse()).isTrue();
    assertThat(basis.needsReview()).isFalse();
  }

  @Test
  void anEndorsedAccountCannotEndorseNorAnIndependent() {
    var endorsed =
        new VerificationBasis(
            account,
            VerificationKind.COMPANY,
            VerificationMethod.ENDORSEMENT,
            company,
            null,
            other,
            false,
            NOW);
    var independent =
        new VerificationBasis(
            account,
            VerificationKind.INDEPENDENT,
            VerificationMethod.INDEPENDENT_OPERATOR,
            null,
            other,
            null,
            false,
            NOW);
    var byEmail =
        new VerificationBasis(
            account,
            VerificationKind.COMPANY,
            VerificationMethod.CORPORATE_EMAIL,
            company,
            null,
            null,
            false,
            NOW);

    assertThat(endorsed.canEndorse()).isFalse();
    assertThat(independent.canEndorse()).isFalse();
    assertThat(byEmail.canEndorse()).isTrue();
  }

  @Test
  void theBadgeComesFromTheKind() {
    assertThat(VerificationKind.COMPANY.badge()).isEqualTo(RecruiterBadge.COMPANY);
    assertThat(VerificationKind.INDEPENDENT.badge()).isEqualTo(RecruiterBadge.INDEPENDENT);
  }

  @Test
  void impossibleCombinationsAreRejected() {
    // Un independiente solo lo concede un operador y no es de una empresa.
    assertThatThrownBy(
            () ->
                new VerificationBasis(
                    account,
                    VerificationKind.INDEPENDENT,
                    VerificationMethod.OPERATOR,
                    null,
                    other,
                    null,
                    false,
                    NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () ->
                new VerificationBasis(
                    account,
                    VerificationKind.INDEPENDENT,
                    VerificationMethod.INDEPENDENT_OPERATOR,
                    company,
                    other,
                    null,
                    false,
                    NOW))
        .isInstanceOf(IllegalArgumentException.class);
    // Una empresa nunca se verifica con la vía de independiente.
    assertThatThrownBy(
            () ->
                new VerificationBasis(
                    account,
                    VerificationKind.COMPANY,
                    VerificationMethod.INDEPENDENT_OPERATOR,
                    company,
                    other,
                    null,
                    false,
                    NOW))
        .isInstanceOf(IllegalArgumentException.class);
    // Un aval dice quién avaló, y solo un aval.
    assertThatThrownBy(
            () ->
                new VerificationBasis(
                    account,
                    VerificationKind.COMPANY,
                    VerificationMethod.ENDORSEMENT,
                    company,
                    null,
                    null,
                    false,
                    NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () ->
                new VerificationBasis(
                    account,
                    VerificationKind.COMPANY,
                    VerificationMethod.OPERATOR,
                    null,
                    other,
                    other,
                    false,
                    NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
