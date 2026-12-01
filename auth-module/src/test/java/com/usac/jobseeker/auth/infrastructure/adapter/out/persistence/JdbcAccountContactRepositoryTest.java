package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.auth.domain.model.ContactEmail;
import com.usac.jobseeker.auth.infrastructure.AuthPostgres;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** La copia del correo contra PostgreSQL 17 (ADR-0032): gana la fuente más reciente. */
class JdbcAccountContactRepositoryTest {

  private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

  private final JdbcClient jdbc = JdbcClient.create(AuthPostgres.dataSource());
  private final JdbcAccountContactRepository repository = new JdbcAccountContactRepository(jdbc);

  private AccountId account() {
    UUID id = UUID.randomUUID();
    jdbc.sql("insert into accounts (id, is_candidate_enabled) values (:id, true)")
        .param("id", id)
        .update();
    return new AccountId(id);
  }

  @Test
  void theFirstSourceIsSavedAndReadBack() {
    AccountId id = account();

    assertThat(repository.saveIfNewer(id, new ContactEmail("ana@example.test"), true, T0)).isTrue();

    var saved = repository.find(id).orElseThrow();
    assertThat(saved.email().value()).isEqualTo("ana@example.test");
    assertThat(saved.verified()).isTrue();
    assertThat(saved.sourceOccurredAt()).isEqualTo(T0);
    assertThat(repository.find(account())).isEmpty();
  }

  @Test
  void onlyALaterSourceReplacesTheAddress() {
    AccountId id = account();
    repository.saveIfNewer(id, new ContactEmail("ana@example.test"), false, T0);

    assertThat(
            repository.saveIfNewer(
                id, new ContactEmail("nueva@example.test"), true, T0.plusSeconds(1)))
        .isTrue();
    assertThat(repository.saveIfNewer(id, new ContactEmail("vieja@example.test"), false, T0))
        .isFalse();
    assertThat(
            repository.saveIfNewer(
                id, new ContactEmail("igual@example.test"), false, T0.plusSeconds(1)))
        .isFalse();

    var saved = repository.find(id).orElseThrow();
    assertThat(saved.email().value()).isEqualTo("nueva@example.test");
    assertThat(saved.verified()).isTrue();
  }

  // El CHECK de la tabla es la segunda defensa contra una inyección de cabeceras en el
  // destinatario.
  @Test
  void theDatabaseRejectsAnAddressWithSpacesOrLineBreaks() {
    AccountId id = account();

    assertThatThrownBy(
            () ->
                jdbc.sql(
                        "insert into account_contacts (account_id, email, email_verified,"
                            + " source_occurred_at, updated_at) values (:id, :email, true, now(), now())")
                    .param("id", id.value())
                    .param("email", "a@b.test\r\nBcc: x@y.test")
                    .update())
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
