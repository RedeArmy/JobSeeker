package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.application.usecase.listrecruiters.RecruiterSummary;
import com.usac.jobseeker.auth.domain.model.VerificationBasis;
import com.usac.jobseeker.auth.domain.model.VerificationKind;
import com.usac.jobseeker.auth.infrastructure.AuthPostgres;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterBadge;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import com.usac.jobseeker.common.domain.model.VerificationMethod;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** La lista del operador trae la insignia, la vía y la revisión pendiente de cada cuenta. */
class JdbcOperatorRecruiterListTest {

  private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MICROS);

  private final JdbcClient jdbc = JdbcClient.create(AuthPostgres.dataSource());
  private final JdbcRecruiterVerificationRepository directory =
      new JdbcRecruiterVerificationRepository(jdbc, account -> {});
  private final JdbcVerificationBasisRepository bases = new JdbcVerificationBasisRepository(jdbc);

  private AccountId recruiter(String verification) {
    UUID id = UUID.randomUUID();
    jdbc.sql(
            "insert into accounts (id, is_recruiter_enabled, recruiter_verification)"
                + " values (:id, true, :verification)")
        .param("id", id)
        .param("verification", verification)
        .update();
    return new AccountId(id);
  }

  private RecruiterSummary summaryOf(RecruiterVerification verification, AccountId account) {
    return directory.findByVerification(verification, 0, 10_000).stream()
        .filter(s -> s.account().equals(account))
        .findFirst()
        .orElseThrow();
  }

  @Test
  void aVerifiedAccountShowsItsBadgeMethodAndPendingReview() {
    AccountId operator = recruiter("VERIFIED");
    AccountId legacy = recruiter("VERIFIED");
    AccountId independent = recruiter("VERIFIED");
    AccountId flagged = recruiter("VERIFIED");
    bases.upsert(
        new VerificationBasis(
            independent,
            VerificationKind.INDEPENDENT,
            VerificationMethod.INDEPENDENT_OPERATOR,
            null,
            operator,
            null,
            false,
            NOW));
    bases.upsert(VerificationBasis.byOperator(flagged, operator, NOW));
    bases.markNeedsReview(flagged);

    var withoutRow = summaryOf(RecruiterVerification.VERIFIED, legacy);
    var indep = summaryOf(RecruiterVerification.VERIFIED, independent);
    var review = summaryOf(RecruiterVerification.VERIFIED, flagged);

    assertThat(withoutRow.badge()).isEqualTo(RecruiterBadge.COMPANY);
    assertThat(withoutRow.method()).isEqualTo(VerificationMethod.OPERATOR);
    assertThat(withoutRow.needsReview()).isFalse();
    assertThat(indep.badge()).isEqualTo(RecruiterBadge.INDEPENDENT);
    assertThat(indep.method()).isEqualTo(VerificationMethod.INDEPENDENT_OPERATOR);
    assertThat(review.needsReview()).isTrue();
    assertThat(bases.find(flagged).orElseThrow().needsReview()).isTrue();
  }

  @Test
  void anAccountThatIsNotVerifiedHasNoBadgeAndNoMethod() {
    AccountId pending = recruiter("UNVERIFIED");

    var summary = summaryOf(RecruiterVerification.UNVERIFIED, pending);

    assertThat(summary.badge()).isEqualTo(RecruiterBadge.NONE);
    assertThat(summary.method()).isNull();
    assertThat(List.of(summary)).hasSize(1);
  }
}
