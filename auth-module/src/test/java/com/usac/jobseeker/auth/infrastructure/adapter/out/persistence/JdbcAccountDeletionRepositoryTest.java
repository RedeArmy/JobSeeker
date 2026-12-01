package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.auth.domain.model.DeletionStatus;
import com.usac.jobseeker.auth.domain.model.IdentityStatus;
import com.usac.jobseeker.auth.infrastructure.AuthPostgres;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * El ciclo de eliminación contra PostgreSQL 17 (ADR-0032): cada transición es un *compare-and-set*
 * con el plazo comparado en la base, y la restricción de fechas rechaza un estado incoherente.
 */
class JdbcAccountDeletionRepositoryTest {

  // Un instante lejano: el listado de vencidas es global y otras pruebas comparten la base.
  private static final Instant T0 = Instant.parse("2200-01-01T00:00:00Z");
  private static final Instant DUE = T0.plus(Duration.ofDays(30));

  private final List<AccountId> changed = new ArrayList<>();
  private final JdbcClient jdbc = JdbcClient.create(AuthPostgres.dataSource());
  private final JdbcAccountDeletionRepository repository =
      new JdbcAccountDeletionRepository(jdbc, changed::add);

  private AccountId account() {
    UUID id = UUID.randomUUID();
    jdbc.sql("insert into accounts (id, is_candidate_enabled) values (:id, true)")
        .param("id", id)
        .update();
    return new AccountId(id);
  }

  private String status(AccountId id) {
    return jdbc.sql("select deletion_status from accounts where id = :id")
        .param("id", id.value())
        .query(String.class)
        .single();
  }

  // BR-DATA-05 y ADR-0022: el correo guardado y las preferencias se borran con la marca.
  @Test
  void anonymizingDeletesTheSavedAddressAndThePreferencesOfThatAccountOnly() {
    AccountId id = account();
    AccountId other = account();
    for (AccountId who : List.of(id, other)) {
      jdbc.sql(
              "insert into account_contacts (account_id, email, email_verified,"
                  + " source_occurred_at, updated_at) values (:id, 'a@b.test', true, now(), now())")
          .param("id", who.value())
          .update();
      jdbc.sql(
              "insert into notification_preferences (account_id, category, enabled, updated_at)"
                  + " values (:id, 'ACCOUNT', false, now())")
          .param("id", who.value())
          .update();
    }
    repository.markPendingDeletion(id, T0, DUE);

    assertThat(repository.markAnonymized(id, DUE)).isTrue();

    assertThat(contacts(id)).isZero();
    assertThat(preferences(id)).isZero();
    assertThat(contacts(other)).isOne();
    assertThat(preferences(other)).isOne();
  }

  private long contacts(AccountId id) {
    return jdbc.sql("select count(*) from account_contacts where account_id = :id")
        .param("id", id.value())
        .query(Long.class)
        .single();
  }

  private long preferences(AccountId id) {
    return jdbc.sql("select count(*) from notification_preferences where account_id = :id")
        .param("id", id.value())
        .query(Long.class)
        .single();
  }

  @Test
  void requestingIsOnlyFromActiveAndNotifiesTheObserver() {
    AccountId id = account();

    assertThat(repository.markPendingDeletion(id, T0, DUE)).isTrue();
    assertThat(repository.markPendingDeletion(id, T0, DUE)).isFalse();

    assertThat(status(id)).isEqualTo("PENDING_DELETION");
    assertThat(changed).containsExactly(id);
  }

  @Test
  void cancellingWorksOnlyBeforeTheDueDateAndClearsTheDates() {
    AccountId early = account();
    AccountId late = account();
    repository.markPendingDeletion(early, T0, DUE);
    repository.markPendingDeletion(late, T0, DUE);

    assertThat(repository.cancelPendingDeletion(early, DUE.minusSeconds(1))).isTrue();
    assertThat(repository.cancelPendingDeletion(late, DUE)).isFalse();

    assertThat(status(early)).isEqualTo("ACTIVE");
    assertThat(
            jdbc.sql("select scheduled_anonymization_at is null from accounts where id = :id")
                .param("id", early.value())
                .query(Boolean.class)
                .single())
        .isTrue();
    assertThat(status(late)).isEqualTo("PENDING_DELETION");
  }

  @Test
  void onlyDueRequestsAreListedOldestFirstAndAnonymizedOnce() {
    AccountId older = account();
    AccountId newer = account();
    AccountId notDue = account();
    repository.markPendingDeletion(older, T0, DUE);
    repository.markPendingDeletion(newer, T0, DUE.plusSeconds(1));
    repository.markPendingDeletion(notDue, T0, DUE.plus(Duration.ofDays(1)));
    Instant at = DUE.plusSeconds(5);

    assertThat(repository.findExpiredDeletions(at, 1_000))
        .containsSubsequence(older, newer)
        .doesNotContain(notDue);
    assertThat(repository.markAnonymized(older, at)).isTrue();
    assertThat(repository.markAnonymized(older, at)).isFalse();
    assertThat(repository.markAnonymized(notDue, at)).isFalse();
    assertThat(repository.findExpiredDeletions(at, 1_000)).doesNotContain(older);
    assertThat(status(older)).isEqualTo("ANONYMIZED");
  }

  @Test
  void theErasureIsRecordedOnceAndReadBackWithTheIdentityStatus() {
    AccountId id = account();
    repository.markPendingDeletion(id, T0, DUE);
    repository.markAnonymized(id, DUE);

    assertThat(repository.erasureState(id))
        .hasValueSatisfying(
            s -> {
              assertThat(s.deletionStatus()).isEqualTo(DeletionStatus.ANONYMIZED);
              assertThat(s.identityStatus()).isEqualTo(IdentityStatus.ACTIVE);
              assertThat(s.identityGone()).isFalse();
            });
    repository.markIdentityErased(id, DUE.plusSeconds(1));
    repository.markIdentityErased(id, DUE.plusSeconds(99));

    assertThat(repository.erasureState(id))
        .hasValueSatisfying(
            s -> {
              assertThat(s.identityErasedAt()).isEqualTo(DUE.plusSeconds(1));
              assertThat(s.identityGone()).isTrue();
            });
    assertThat(repository.erasureState(new AccountId(UUID.randomUUID()))).isEmpty();
  }

  // La base es la última defensa: una pendiente sin fechas o un borrado sin anonimizar no entran.
  @Test
  void theDatabaseRejectsDatesThatDoNotMatchTheStatus() {
    AccountId id = account();
    var pendingWithoutDates =
        jdbc.sql("update accounts set deletion_status = 'PENDING_DELETION' where id = :id")
            .param("id", id.value());
    var erasedWithoutAnonymizing =
        jdbc.sql("update accounts set identity_erased_at = now() where id = :id")
            .param("id", id.value());

    assertThatThrownBy(pendingWithoutDates::update)
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(erasedWithoutAnonymizing::update)
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  // BR-DATA-06: pendientes son las anonimizadas sin 2xx y sin identidad borrada por el webhook.
  @Test
  void pendingErasuresAreTheAnonymizedOnesNotYetConfirmed() {
    AccountId waiting = account();
    AccountId confirmed = account();
    AccountId goneByWebhook = account();
    for (AccountId id : List.of(waiting, confirmed, goneByWebhook)) {
      repository.markPendingDeletion(id, T0, DUE);
      repository.markAnonymized(id, DUE);
    }
    repository.markIdentityErased(confirmed, DUE.plusSeconds(1));
    jdbc.sql("update accounts set identity_status = 'DELETED' where id = :id")
        .param("id", goneByWebhook.value())
        .update();

    assertThat(repository.findPendingErasures(1_000))
        .contains(waiting)
        .doesNotContain(confirmed, goneByWebhook);
    var pending = repository.pendingErasures();
    assertThat(pending.count()).isPositive();
    assertThat(pending.oldestAnonymizedAt()).isNotNull();
  }
}
