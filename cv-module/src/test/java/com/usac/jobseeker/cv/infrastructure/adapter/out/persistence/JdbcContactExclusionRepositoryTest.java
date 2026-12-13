package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.managecompanyexclusions.CompanyExclusion;
import com.usac.jobseeker.cv.application.usecase.managerecruiterexclusions.RecruiterExclusion;
import com.usac.jobseeker.cv.domain.model.CandidateProfileId;
import com.usac.jobseeker.cv.infrastructure.CvPostgres;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Las listas de exclusión contra Postgres real (ADR-0032). */
class JdbcContactExclusionRepositoryTest {

  private static final Instant NOW = Instant.parse("2026-12-12T10:00:00Z");

  private final JdbcClient jdbc = JdbcClient.create(CvPostgres.dataSource());
  private final JdbcContactExclusionRepository repository =
      new JdbcContactExclusionRepository(jdbc);

  private AccountId account() {
    AccountId account = new AccountId(UUID.randomUUID());
    jdbc.sql("insert into accounts (id, is_candidate_enabled) values (:id, true)")
        .param("id", account.value())
        .update();
    return account;
  }

  private CandidateProfileId profileOf(AccountId account) {
    UUID id = UUID.randomUUID();
    jdbc.sql(
            "insert into candidate_profiles (id, account_id, contact_email, availability_status)"
                + " values (:id, :account, 'ana@example.test', 'OPEN')")
        .param("id", id)
        .param("account", account.value())
        .update();
    return new CandidateProfileId(id);
  }

  @Test
  void companyNamesAreUniqueWithoutCaseAndListedByName() {
    AccountId candidate = account();
    CandidateProfileId profile = profileOf(candidate);
    var zeta = new CompanyExclusion(UUID.randomUUID(), "Zeta", NOW);
    var acme = new CompanyExclusion(UUID.randomUUID(), "Acme", NOW);

    assertThat(repository.insert(profile, zeta, "zeta")).isTrue();
    assertThat(repository.insert(profile, acme, "acme")).isTrue();
    assertThat(
            repository.insert(
                profile, new CompanyExclusion(UUID.randomUUID(), "ACME", NOW), "acme"))
        .isFalse();

    assertThat(repository.list(profile)).containsExactly(acme, zeta);
    assertThat(repository.excludedCompanyNames(candidate))
        .containsExactlyInAnyOrder("Acme", "Zeta");
    assertThat(repository.delete(profileOf(account()), acme.id())).as("de otro perfil").isFalse();
    assertThat(repository.delete(profile, acme.id())).isTrue();
    assertThat(repository.list(profile)).containsExactly(zeta);
  }

  @Test
  void aRecruiterListIsIdempotentAndSeenFromBothSides() {
    AccountId recruiter = account();
    AccountId candidate = account();
    CandidateProfileId profile = profileOf(candidate);
    var exclusion = new RecruiterExclusion(profile.value(), NOW);

    assertThat(repository.ownerOf(profile.value())).contains(candidate);
    assertThat(repository.ownerOf(UUID.randomUUID())).isEmpty();
    repository.insert(recruiter, exclusion);
    repository.insert(recruiter, exclusion);

    assertThat(repository.count(recruiter)).isEqualTo(1);
    assertThat(repository.list(recruiter)).containsExactly(exclusion);
    assertThat(repository.recruitersWhoExcluded(candidate)).containsExactly(recruiter);
    assertThat(repository.recruitersWhoExcluded(account())).isEmpty();
    assertThat(repository.excludedAccounts(candidate)).isEmpty();
    assertThat(repository.delete(recruiter, profile.value())).isTrue();
    assertThat(repository.delete(recruiter, profile.value())).isFalse();
  }

  @Test
  void theAccountExclusionListAlsoCounts() {
    AccountId candidate = account();
    AccountId excluded = account();
    jdbc.sql(
            "insert into candidate_availability_exclusions (id, candidate_profile_id,"
                + " excluded_account_id, created_at) values (:id, :profile, :excluded, now())")
        .param("id", UUID.randomUUID())
        .param("profile", profileOf(candidate).value())
        .param("excluded", excluded.value())
        .update();

    assertThat(repository.excludedAccounts(candidate)).containsExactly(excluded);
  }
}
