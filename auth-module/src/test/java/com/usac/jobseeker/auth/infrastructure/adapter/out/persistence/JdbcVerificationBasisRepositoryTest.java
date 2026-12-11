package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.auth.domain.model.VerificationBasis;
import com.usac.jobseeker.auth.domain.model.VerificationKind;
import com.usac.jobseeker.auth.infrastructure.AuthPostgres;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterBadge;
import com.usac.jobseeker.common.domain.model.VerificationMethod;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** La base de la verificación y la insignia contra Postgres real. */
class JdbcVerificationBasisRepositoryTest {

  private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MICROS);

  private final JdbcClient jdbc = JdbcClient.create(AuthPostgres.dataSource());
  private final JdbcVerificationBasisRepository store = new JdbcVerificationBasisRepository(jdbc);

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

  private UUID company() {
    UUID id = UUID.randomUUID();
    jdbc.sql("insert into companies (id, name, created_at) values (:id, :name, now())")
        .param("id", id)
        .param("name", "Empresa " + id)
        .update();
    return id;
  }

  @Test
  void aBasisIsReadBackIdenticalAndReplacedOnUpsert() {
    AccountId account = recruiter("VERIFIED");
    AccountId operator = recruiter("VERIFIED");
    VerificationBasis first = VerificationBasis.byOperator(account, operator, NOW);

    store.upsert(first);
    assertThat(store.find(account)).contains(first);

    VerificationBasis byEmail =
        new VerificationBasis(
            account,
            VerificationKind.COMPANY,
            VerificationMethod.CORPORATE_EMAIL,
            company(),
            null,
            null,
            false,
            NOW);
    store.upsert(byEmail);
    assertThat(store.find(account)).contains(byEmail);
    assertThat(store.findAll(List.of(account, operator))).containsOnlyKeys(account);
    assertThat(store.findAll(List.of())).isEmpty();
  }

  @Test
  void theDatabaseRepeatsTheKindAndMethodRules() {
    AccountId account = recruiter("VERIFIED");

    assertThatThrownBy(
            () ->
                jdbc.sql(
                        "insert into recruiter_verifications (account_id, kind, method,"
                            + " verified_at) values (:id, 'INDEPENDENT', 'OPERATOR', now())")
                    .param("id", account.value())
                    .update())
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(
            () ->
                jdbc.sql(
                        "insert into recruiter_verifications (account_id, kind, method,"
                            + " verified_at) values (:id, 'COMPANY', 'ENDORSEMENT', now())")
                    .param("id", account.value())
                    .update())
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void theBadgeFollowsTheStateAndTheKind() {
    AccountId company = recruiter("VERIFIED");
    AccountId legacy = recruiter("VERIFIED");
    AccountId independent = recruiter("VERIFIED");
    AccountId suspended = recruiter("SUSPENDED");
    AccountId none = recruiter("UNVERIFIED");
    store.upsert(VerificationBasis.byOperator(company, null, NOW));
    store.upsert(
        new VerificationBasis(
            independent,
            VerificationKind.INDEPENDENT,
            VerificationMethod.INDEPENDENT_OPERATOR,
            null,
            null,
            null,
            false,
            NOW));

    var badges = store.badgesOf(List.of(company, legacy, independent, suspended, none));

    assertThat(badges.get(company)).isEqualTo(RecruiterBadge.COMPANY);
    // Verificada sin fila (anterior a las vías nuevas): de empresa.
    assertThat(badges.get(legacy)).isEqualTo(RecruiterBadge.COMPANY);
    assertThat(badges.get(independent)).isEqualTo(RecruiterBadge.INDEPENDENT);
    assertThat(badges.get(suspended)).isEqualTo(RecruiterBadge.NONE);
    assertThat(badges.get(none)).isEqualTo(RecruiterBadge.NONE);
    assertThat(store.badgesOf(List.of())).isEmpty();
  }

  @Test
  void aSuspendedAccountWithALeftoverRowHasNoBadge() {
    AccountId account = recruiter("SUSPENDED");
    store.upsert(VerificationBasis.byOperator(account, null, NOW));

    assertThat(store.badgesOf(List.of(account)).get(account)).isEqualTo(RecruiterBadge.NONE);
  }

  // D78: perder la verificación revoca los avales dados y deja a los avalados para revisión.
  @Test
  void revokingTheEndorsementsGivenFlagsWhoWasEndorsedAndRemovingFreesTheSlot() {
    AccountId endorser = recruiter("VERIFIED");
    AccountId endorsed = recruiter("VERIFIED");
    UUID company = company();
    store.upsert(VerificationBasis.byOperator(endorser, null, NOW));
    store.upsert(
        new VerificationBasis(
            endorsed,
            VerificationKind.COMPANY,
            VerificationMethod.ENDORSEMENT,
            company,
            null,
            endorser,
            false,
            NOW));
    jdbc.sql(
            "insert into recruiter_endorsements (endorser_account_id, endorsed_account_id,"
                + " status, created_at) values (:a, :b, 'ACTIVE', now())")
        .param("a", endorser.value())
        .param("b", endorsed.value())
        .update();

    assertThat(store.revokeEndorsementsGivenBy(endorser, NOW)).isEqualTo(1);

    assertThat(store.find(endorsed).orElseThrow().needsReview()).isTrue();
    assertThat(store.revokeEndorsementsGivenBy(endorser, NOW)).isZero();
    store.remove(endorsed, NOW);
    assertThat(store.find(endorsed)).isEmpty();
  }

  @Test
  void removingARecordedAccountRevokesTheEndorsementsItReceived() {
    AccountId endorser = recruiter("VERIFIED");
    AccountId endorsed = recruiter("VERIFIED");
    store.upsert(
        new VerificationBasis(
            endorsed,
            VerificationKind.COMPANY,
            VerificationMethod.ENDORSEMENT,
            company(),
            null,
            endorser,
            false,
            NOW));
    jdbc.sql(
            "insert into recruiter_endorsements (endorser_account_id, endorsed_account_id,"
                + " status, created_at) values (:a, :b, 'ACTIVE', now())")
        .param("a", endorser.value())
        .param("b", endorsed.value())
        .update();

    store.remove(endorsed, NOW);

    assertThat(
            jdbc.sql("select status from recruiter_endorsements where endorsed_account_id = :b")
                .param("b", endorsed.value())
                .query(String.class)
                .single())
        .isEqualTo("REVOKED");
  }
}
