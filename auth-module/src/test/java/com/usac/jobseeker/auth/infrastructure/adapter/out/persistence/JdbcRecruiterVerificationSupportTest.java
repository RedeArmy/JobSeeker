package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.application.support.CompanyEmailDomainStorePort.AddResult;
import com.usac.jobseeker.auth.domain.model.RecruiterEmailChallenge;
import com.usac.jobseeker.auth.infrastructure.AuthPostgres;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Desafíos, dominios y avales contra Postgres real (ADR-0032). */
class JdbcRecruiterVerificationSupportTest {

  private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MICROS);

  private final JdbcClient jdbc = JdbcClient.create(AuthPostgres.dataSource());
  private final JdbcRecruiterEmailChallengeRepository challenges =
      new JdbcRecruiterEmailChallengeRepository(jdbc);
  private final JdbcCompanyEmailDomainRepository domains =
      new JdbcCompanyEmailDomainRepository(jdbc);
  private final JdbcRecruiterEndorsementRepository endorsements =
      new JdbcRecruiterEndorsementRepository(jdbc);

  private AccountId recruiter() {
    UUID id = UUID.randomUUID();
    jdbc.sql(
            "insert into accounts (id, is_recruiter_enabled, recruiter_verification)"
                + " values (:id, true, 'UNVERIFIED')")
        .param("id", id)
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

  private RecruiterEmailChallenge open(AccountId account, UUID company, Instant expires) {
    return RecruiterEmailChallenge.open(
        UUID.randomUUID(), account, company, "ana@acme.com", NOW, expires);
  }

  @Test
  void aNewChallengeSupersedesThePendingOneAndTheAddressLivesOnlyUntilSent() {
    AccountId account = recruiter();
    UUID company = company();
    var first = open(account, company, NOW.plusSeconds(3600));
    var second = open(account, company, NOW.plusSeconds(3600));

    challenges.replacePending(first, NOW);
    challenges.replacePending(second, NOW);

    assertThat(challenges.findById(first.id()).orElseThrow().status())
        .isEqualTo(RecruiterEmailChallenge.Status.SUPERSEDED);
    assertThat(challenges.findById(second.id()).orElseThrow().isPending()).isTrue();
    assertThat(challenges.countCreatedSince(account, NOW.minusSeconds(60))).isEqualTo(2);

    assertThat(challenges.markSent(second.id(), NOW)).isTrue();
    assertThat(challenges.markSent(second.id(), NOW)).isFalse();
    assertThat(challenges.findById(second.id()).orElseThrow().address()).isNull();
    assertThat(
            jdbc.sql(
                    "select count(*) from recruiter_email_challenges where email_address is not null and id = :id")
                .param("id", second.id())
                .query(Long.class)
                .single())
        .isZero();
  }

  @Test
  void aChallengeConfirmsOnceAndOverdueOnesExpireWithoutKeepingTheAddress() {
    AccountId account = recruiter();
    UUID company = company();
    var live = open(account, company, NOW.plusSeconds(3600));
    challenges.replacePending(live, NOW);

    assertThat(challenges.markConfirmed(live.id())).isTrue();
    assertThat(challenges.markConfirmed(live.id())).isFalse();

    AccountId other = recruiter();
    var overdue = open(other, company, NOW.plusSeconds(1));
    challenges.replacePending(overdue, NOW);

    assertThat(challenges.expireDue(NOW.plusSeconds(10), 10)).isEqualTo(1);
    assertThat(challenges.expireDue(NOW.plusSeconds(10), 10)).isZero();
    assertThat(challenges.findById(overdue.id()).orElseThrow().status())
        .isEqualTo(RecruiterEmailChallenge.Status.EXPIRED);
    assertThat(challenges.findById(overdue.id()).orElseThrow().address()).isNull();
  }

  @Test
  void aDomainBelongsToOneCompanyAndRepeatingItIsHarmless() {
    UUID acme = company();
    UUID beta = company();
    String domain = "d" + UUID.randomUUID().toString().substring(0, 8) + ".com";

    assertThat(domains.add(acme, domain, NOW)).isEqualTo(AddResult.ADDED);
    assertThat(domains.add(acme, domain, NOW)).isEqualTo(AddResult.ALREADY_THERE);
    assertThat(domains.add(beta, domain, NOW)).isEqualTo(AddResult.TAKEN_BY_ANOTHER);
    assertThat(domains.add(UUID.randomUUID(), "x" + domain, NOW))
        .isEqualTo(AddResult.NO_SUCH_COMPANY);
    assertThat(domains.domainsOf(acme)).containsExactly(domain);

    assertThat(domains.remove(beta, domain)).isFalse();
    assertThat(domains.remove(acme, domain)).isTrue();
    assertThat(domains.domainsOf(acme)).isEmpty();
  }

  @Test
  void endorsementsAreCountedActivatedAndRevokedOnceAndNeverRepeatedWhileActive() {
    AccountId ana = recruiter();
    AccountId luis = recruiter();
    AccountId eva = recruiter();

    endorsements.lockEndorser(ana);
    endorsements.activate(ana, luis, NOW);
    endorsements.activate(ana, eva, NOW);
    assertThat(endorsements.countActiveGivenBy(ana)).isEqualTo(2);
    // Avalar de nuevo a quien ya está avalado no duplica la fila: sigue contando una vez.
    endorsements.activate(ana, luis, NOW);
    assertThat(endorsements.countActiveGivenBy(ana)).isEqualTo(2);

    assertThat(endorsements.revoke(ana, luis, NOW)).isTrue();
    assertThat(endorsements.revoke(ana, luis, NOW)).isFalse();
    assertThat(endorsements.countActiveGivenBy(ana)).isEqualTo(1);
  }
}
