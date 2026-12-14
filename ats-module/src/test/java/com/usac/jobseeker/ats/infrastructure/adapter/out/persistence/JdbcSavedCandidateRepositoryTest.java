package com.usac.jobseeker.ats.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.ats.application.support.SavedCandidateStorePort.Saved;
import com.usac.jobseeker.ats.infrastructure.AtsPostgres;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** `saved_candidates` contra PostgreSQL real (ADR-0032, ADR-0035 §8). */
class JdbcSavedCandidateRepositoryTest {

  private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");

  private final JdbcClient jdbc = JdbcClient.create(AtsPostgres.dataSource());
  private final JdbcSavedCandidateRepository store = new JdbcSavedCandidateRepository(jdbc);

  private AccountId account() {
    return new AccountId(AtsPostgres.parties(jdbc).account());
  }

  private static Saved saved(AccountId candidate, Instant at) {
    return new Saved(UUID.randomUUID(), candidate, at);
  }

  @Test
  void savingIsIdempotentPersonalAndErasedFromBothSides() {
    AccountId recruiter = account();
    AccountId colleague = account();
    AccountId first = account();
    AccountId second = account();

    Saved kept = store.save(saved(first, NOW), recruiter);
    assertThat(store.save(saved(first, NOW.plusSeconds(5)), recruiter)).isEqualTo(kept);
    Saved newer = store.save(saved(second, NOW.plusSeconds(60)), recruiter);
    store.save(saved(first, NOW), colleague);

    assertThat(store.count(recruiter)).isEqualTo(2);
    assertThat(store.list(recruiter)).containsExactly(newer, kept);
    assertThat(store.find(recruiter, kept.id())).contains(kept);
    assertThat(store.find(colleague, kept.id())).isEmpty();
    assertThat(store.delete(colleague, kept.id())).isFalse();
    assertThat(store.delete(recruiter, newer.id())).isTrue();

    assertThat(store.eraseOf(first)).isEqualTo(2);
    assertThat(store.list(recruiter)).isEmpty();
    assertThat(store.list(colleague)).isEmpty();
  }
}
