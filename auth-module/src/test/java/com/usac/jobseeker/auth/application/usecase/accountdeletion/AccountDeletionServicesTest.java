package com.usac.jobseeker.auth.application.usecase.accountdeletion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.auth.application.support.AccountDeletionPolicy;
import com.usac.jobseeker.auth.application.support.BackupLinks;
import com.usac.jobseeker.auth.application.support.DeletionEvents;
import com.usac.jobseeker.auth.application.usecase.cancelaccountdeletion.CancelAccountDeletionCommand;
import com.usac.jobseeker.auth.application.usecase.cancelaccountdeletion.CancelAccountDeletionService;
import com.usac.jobseeker.auth.application.usecase.completeaccountdeletion.CompleteAccountDeletionCommand;
import com.usac.jobseeker.auth.application.usecase.completeaccountdeletion.CompleteAccountDeletionService;
import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.EraseClavarisIdentityCommand;
import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.EraseClavarisIdentityService;
import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.IdentityErasurePendingException;
import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.IdentityErasurePort.Outcome;
import com.usac.jobseeker.auth.application.usecase.listexpiredaccountdeletions.ListExpiredAccountDeletionsQuery;
import com.usac.jobseeker.auth.application.usecase.listexpiredaccountdeletions.ListExpiredAccountDeletionsService;
import com.usac.jobseeker.auth.application.usecase.requestaccountdeletion.DeletionScheduled;
import com.usac.jobseeker.auth.application.usecase.requestaccountdeletion.RequestAccountDeletionCommand;
import com.usac.jobseeker.auth.application.usecase.requestaccountdeletion.RequestAccountDeletionService;
import com.usac.jobseeker.auth.application.usecase.retrypendingidentityerasures.RetryPendingIdentityErasuresService;
import com.usac.jobseeker.auth.application.usecase.retrypendingidentityerasures.RetryPendingIdentityErasuresUseCase.Result;
import com.usac.jobseeker.auth.domain.event.AccountAnonymized;
import com.usac.jobseeker.auth.domain.model.DeletionStatus;
import com.usac.jobseeker.auth.domain.model.IdentityStatus;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * El ciclo de eliminación de la cuenta (tdd/account-lifecycle.md, BR-DATA-04 a 06): pedir, cancelar
 * dentro del plazo, el lote que la cierra y la cascada a Clavaris sin oráculo (D4).
 */
class AccountDeletionServicesTest {

  private static final Instant START = Instant.parse("2026-11-29T10:00:00Z");

  private final InMemoryAccountDeletions store = new InMemoryAccountDeletions();
  private final List<String> metrics = new ArrayList<>();
  private final List<OutboxEvent> events = new ArrayList<>();
  private final List<AccountId> erasures = new ArrayList<>();
  private Instant now = START;
  private Outcome clavarisAnswers = Outcome.ERASED;

  private final Clock clock =
      new Clock() {
        @Override
        public ZoneId getZone() {
          return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
          return this;
        }

        @Override
        public Instant instant() {
          return now;
        }
      };

  private final com.usac.jobseeker.auth.application.usecase.company.InMemoryCompanies companies =
      new com.usac.jobseeker.auth.application.usecase.company.InMemoryCompanies();
  private final List<OutboxEvent> deletionEvents = new ArrayList<>();
  private final DeletionEvents announce =
      new DeletionEvents(
          new BackupLinks(companies, companies),
          deletionEvents::add,
          UUID::randomUUID,
          entry -> {});

  private final RequestAccountDeletionService request =
      new RequestAccountDeletionService(
          store,
          new AccountDeletionPolicy(30),
          (u, o) -> metrics.add(u + ":" + o),
          clock,
          announce);
  private final CancelAccountDeletionService cancel =
      new CancelAccountDeletionService(store, (u, o) -> metrics.add(u + ":" + o), clock, announce);
  private final ListExpiredAccountDeletionsService expired =
      new ListExpiredAccountDeletionsService(store, clock);
  private final CompleteAccountDeletionService complete =
      new CompleteAccountDeletionService(
          store,
          events::add,
          (u, o) -> metrics.add(u + ":" + o),
          clock,
          UUID::randomUUID,
          entry -> {});
  private final EraseClavarisIdentityService erase =
      new EraseClavarisIdentityService(
          store,
          account -> {
            erasures.add(account);
            return clavarisAnswers;
          },
          (u, o) -> metrics.add(u + ":" + o),
          clock,
          entry -> {});

  private AccountId account() {
    AccountId id = new AccountId(UUID.randomUUID());
    store.add(id);
    return id;
  }

  private AccountId pastGrace() {
    AccountId id = account();
    request.execute(new RequestAccountDeletionCommand(id));
    now = START.plus(Duration.ofDays(30));
    return id;
  }

  // ---- pedir ----

  @Test
  void requestingSuspendsTheAccountWithTheGracePeriodFromNow() {
    AccountId id = account();

    DeletionScheduled scheduled = request.execute(new RequestAccountDeletionCommand(id));

    assertThat(scheduled.requestedAt()).isEqualTo(START);
    assertThat(scheduled.scheduledAnonymizationAt()).isEqualTo(START.plus(Duration.ofDays(30)));
    assertThat(store.rows.get(id).status).isEqualTo(DeletionStatus.PENDING_DELETION);
    assertThat(metrics).containsExactly("request_account_deletion:requested");
  }

  @Test
  void aSecondRequestLosesTheCompareAndSet() {
    AccountId id = account();
    request.execute(new RequestAccountDeletionCommand(id));
    var again = new RequestAccountDeletionCommand(id);

    assertThatThrownBy(() -> request.execute(again)).isInstanceOf(StaleStateException.class);
    assertThat(metrics).contains("request_account_deletion:stale");
  }

  @Test
  void theGracePeriodIsBoundedToAYear() {
    assertThat(new AccountDeletionPolicy(1).gracePeriod()).isEqualTo(Duration.ofDays(1));
    assertThatThrownBy(() -> new AccountDeletionPolicy(0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new AccountDeletionPolicy(366))
        .isInstanceOf(IllegalArgumentException.class);
  }

  // ---- cancelar ----

  // BR-DATA-04: volver a entrar dentro del plazo deja la cuenta como estaba.
  @Test
  void aLoginWithinTheGracePeriodCancelsAndClearsTheDates() {
    AccountId id = account();
    request.execute(new RequestAccountDeletionCommand(id));
    now = START.plus(Duration.ofDays(29));

    assertThat(cancel.execute(new CancelAccountDeletionCommand(id))).isTrue();

    assertThat(store.rows.get(id).status).isEqualTo(DeletionStatus.ACTIVE);
    assertThat(store.rows.get(id).scheduledAt).isNull();
    assertThat(metrics).contains("cancel_account_deletion:cancelled");
    // BR-JOB-24 y 25: `job` se entera por estos dos eventos.
    assertThat(deletionEvents)
        .extracting(OutboxEvent::eventType)
        .containsExactly("account.deletion_requested", "account.deletion_cancelled");
  }

  @Test
  void aLoginAfterTheGracePeriodOrWithoutARequestCancelsNothing() {
    AccountId expiredOne = pastGrace();
    AccountId active = account();

    assertThat(cancel.execute(new CancelAccountDeletionCommand(expiredOne))).isFalse();
    assertThat(cancel.execute(new CancelAccountDeletionCommand(active))).isFalse();
    assertThat(store.rows.get(expiredOne).status).isEqualTo(DeletionStatus.PENDING_DELETION);
  }

  // ---- el lote ----

  @Test
  void onlyExpiredRequestsAreListedOldestFirstAndCompletedOnce() {
    AccountId first = pastGrace();
    now = START.plus(Duration.ofDays(1));
    AccountId second = account();
    request.execute(new RequestAccountDeletionCommand(second));
    AccountId notYet = account();
    now = START.plus(Duration.ofDays(31));
    request.execute(new RequestAccountDeletionCommand(notYet));

    assertThat(expired.execute(new ListExpiredAccountDeletionsQuery(10)))
        .containsExactly(first, second);
    assertThat(complete.execute(new CompleteAccountDeletionCommand(first))).isTrue();
    assertThat(complete.execute(new CompleteAccountDeletionCommand(first))).isFalse();
    assertThat(complete.execute(new CompleteAccountDeletionCommand(notYet))).isFalse();
    assertThat(store.rows.get(first).status).isEqualTo(DeletionStatus.ANONYMIZED);
    assertThat(events)
        .singleElement()
        .satisfies(
            e -> {
              assertThat(e.eventType()).isEqualTo(AccountAnonymized.EVENT_TYPE);
              assertThat(e.aggregateId()).isEqualTo(first.value());
              assertThat(e.payload()).isEqualTo("{\"accountId\":\"" + first + "\"}");
            });
    assertThat(metrics)
        .contains("complete_account_deletion:anonymized", "complete_account_deletion:skipped");
  }

  @Test
  void theListLimitIsBounded() {
    assertThatThrownBy(() -> new ListExpiredAccountDeletionsQuery(0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new ListExpiredAccountDeletionsQuery(1_001))
        .isInstanceOf(IllegalArgumentException.class);
  }

  // ---- la cascada a Clavaris (BR-DATA-06) ----

  private AccountId anonymized() {
    AccountId id = pastGrace();
    complete.execute(new CompleteAccountDeletionCommand(id));
    return id;
  }

  @Test
  void a2xxIsRecordedAndARepeatedEventCallsClavarisNoMore() {
    AccountId id = anonymized();

    erase.execute(new EraseClavarisIdentityCommand(id));
    erase.execute(new EraseClavarisIdentityCommand(id));

    assertThat(erasures).containsExactly(id);
    assertThat(store.rows.get(id).erasedAt).isEqualTo(now);
    assertThat(metrics)
        .contains("erase_clavaris_identity:erased", "erase_clavaris_identity:already_erased");
  }

  // D4: un 403 no es un éxito; la bandeja reintenta hasta que el webhook diga que no existe.
  @Test
  void aRefusalIsRetriedUntilTheWebhookSaysTheIdentityIsGone() {
    AccountId id = anonymized();
    clavarisAnswers = Outcome.REFUSED;
    var command = new EraseClavarisIdentityCommand(id);

    assertThatThrownBy(() -> erase.execute(command))
        .isInstanceOf(IdentityErasurePendingException.class);
    assertThat(store.rows.get(id).erasedAt).isNull();
    store.rows.get(id).identity = IdentityStatus.DELETED;
    erase.execute(command);

    assertThat(erasures).hasSize(1);
    assertThat(metrics)
        .contains("erase_clavaris_identity:refused", "erase_clavaris_identity:already_erased");
  }

  @Test
  void anUnavailableClavarisIsRetried() {
    AccountId id = anonymized();
    clavarisAnswers = Outcome.UNAVAILABLE;
    var command = new EraseClavarisIdentityCommand(id);

    assertThatThrownBy(() -> erase.execute(command))
        .isInstanceOf(IdentityErasurePendingException.class)
        .hasMessageContaining("UNAVAILABLE");
    assertThat(metrics).contains("erase_clavaris_identity:unavailable");
  }

  // Solo una cuenta anonimizada se borra en Clavaris: nunca una activa por un evento raro.
  @Test
  void anAccountThatIsNotAnonymizedIsNeverErased() {
    AccountId active = account();

    erase.execute(new EraseClavarisIdentityCommand(active));
    erase.execute(new EraseClavarisIdentityCommand(new AccountId(UUID.randomUUID())));

    assertThat(erasures).isEmpty();
    assertThat(metrics)
        .containsExactly(
            "erase_clavaris_identity:not_anonymized", "erase_clavaris_identity:not_anonymized");
  }

  // BR-DATA-06: sin clave o con Clavaris caído no se da por perdido; se insiste hasta que conste.
  @Test
  void pendingErasuresAreRetriedUntilClavarisConfirmsThem() {
    AccountId first = anonymized();
    var retry =
        new RetryPendingIdentityErasuresService(
            store, erase, (u, o) -> metrics.add(u + ":" + o), 10);
    clavarisAnswers = Outcome.UNAVAILABLE;

    assertThat(retry.execute()).isEqualTo(new Result(1, 0, 1));
    assertThat(retry.execute()).isEqualTo(new Result(1, 0, 1));
    assertThat(store.pendingErasures().count()).isOne();
    assertThat(store.pendingErasures().oldestAnonymizedAt()).isEqualTo(now);
    clavarisAnswers = Outcome.ERASED;

    assertThat(retry.execute()).isEqualTo(new Result(1, 1, 0));
    assertThat(retry.execute()).isEqualTo(new Result(0, 0, 0));

    assertThat(store.rows.get(first).erasedAt).isEqualTo(now);
    assertThat(erasures).hasSize(3);
    assertThat(metrics)
        .contains(
            "retry_pending_identity_erasures:pending", "retry_pending_identity_erasures:clean");
  }

  @Test
  void theRetryBatchSizeMustBePositive() {
    assertThatThrownBy(() -> new RetryPendingIdentityErasuresService(store, erase, (u, o) -> {}, 0))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
