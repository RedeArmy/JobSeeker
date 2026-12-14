package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.domain.model.ExperienceProposal;
import com.usac.jobseeker.cv.infrastructure.CvPostgres;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** `experience_proposals` contra PostgreSQL real (ADR-0032, ADR-0035 D13). */
class JdbcExperienceProposalRepositoryTest {

  private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");

  private final JdbcClient jdbc = JdbcClient.create(CvPostgres.dataSource());
  private final JdbcExperienceProposalRepository proposals =
      new JdbcExperienceProposalRepository(jdbc);

  private AccountId account() {
    UUID id = UUID.randomUUID();
    jdbc.sql("insert into accounts (id, is_candidate_enabled) values (:id, true)")
        .param("id", id)
        .update();
    return new AccountId(id);
  }

  private static ExperienceProposal proposal(AccountId account, UUID application) {
    return new ExperienceProposal(
        UUID.randomUUID(),
        account,
        application,
        "Desarrolladora",
        null,
        "Descripción",
        LocalDate.of(2026, 12, 1));
  }

  @Test
  void oneProposalPerApplicationAnsweredOnlyOnce() {
    AccountId account = account();
    UUID application = UUID.randomUUID();
    ExperienceProposal first = proposal(account, application);

    proposals.insertIfAbsent(first, NOW);
    proposals.insertIfAbsent(proposal(account, application), NOW);

    assertThat(proposals.pending(account)).containsExactly(first);
    assertThat(proposals.findPending(account(), first.id())).isEmpty();
    assertThat(proposals.decide(first.id(), true, NOW)).isTrue();
    assertThat(proposals.decide(first.id(), false, NOW)).isFalse();
    // Contestada, no se retira ni se vuelve a proponer.
    proposals.deletePending(application);
    proposals.insertIfAbsent(proposal(account, application), NOW);
    assertThat(proposals.pending(account)).isEmpty();
  }

  @Test
  void anUnansweredProposalCanBeWithdrawn() {
    AccountId account = account();
    UUID application = UUID.randomUUID();
    proposals.insertIfAbsent(proposal(account, application), NOW);

    proposals.deletePending(application);

    assertThat(proposals.pending(account)).isEmpty();
  }
}
