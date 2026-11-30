package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.domain.model.LegalDocument;
import com.usac.jobseeker.auth.domain.model.LegalDocument.Kind;
import com.usac.jobseeker.auth.infrastructure.AuthPostgres;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Las aceptaciones contra PostgreSQL 17: por versión, y la primera fecha se conserva. */
class JdbcLegalAcceptanceRepositoryTest {

  private static final Instant FIRST = Instant.parse("2026-11-29T10:00:00Z");
  private static final LegalDocument TERMS = new LegalDocument(Kind.TERMS, "v1", "https://t");
  private static final LegalDocument PRIVACY = new LegalDocument(Kind.PRIVACY, "p1", "https://p");

  private final JdbcClient jdbc = JdbcClient.create(AuthPostgres.dataSource());
  private final JdbcLegalAcceptanceRepository repository = new JdbcLegalAcceptanceRepository(jdbc);

  private AccountId account() {
    UUID id = UUID.randomUUID();
    jdbc.sql("insert into accounts (id, is_candidate_enabled) values (:id, true)")
        .param("id", id)
        .update();
    return new AccountId(id);
  }

  @Test
  void allMustBeAcceptedInTheirVersionAndTheFirstDateIsKept() {
    AccountId id = account();

    assertThat(repository.acceptedAll(id, List.of(TERMS, PRIVACY))).isFalse();
    repository.record(id, List.of(TERMS), FIRST);
    assertThat(repository.acceptedAll(id, List.of(TERMS, PRIVACY))).isFalse();
    repository.record(id, List.of(TERMS, PRIVACY), FIRST.plusSeconds(60));

    assertThat(repository.acceptedAll(id, List.of(TERMS, PRIVACY))).isTrue();
    assertThat(
            repository.acceptedAll(id, List.of(new LegalDocument(Kind.TERMS, "v2", "https://t"))))
        .isFalse();
    assertThat(repository.acceptedAll(account(), List.of(TERMS))).isFalse();
    assertThat(
            jdbc.sql(
                    "select accepted_at = :first from legal_acceptances"
                        + " where account_id = :id and document = 'TERMS'")
                .param("first", java.time.OffsetDateTime.ofInstant(FIRST, java.time.ZoneOffset.UTC))
                .param("id", id.value())
                .query(Boolean.class)
                .single())
        .isTrue();
  }
}
