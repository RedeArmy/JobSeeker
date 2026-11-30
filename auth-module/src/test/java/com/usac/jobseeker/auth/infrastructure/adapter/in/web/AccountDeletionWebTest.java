package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.EraseClavarisIdentityCommand;
import com.usac.jobseeker.auth.application.usecase.requestaccountdeletion.DeletionScheduled;
import com.usac.jobseeker.auth.application.usecase.requestaccountdeletion.RequestAccountDeletionCommand;
import com.usac.jobseeker.auth.domain.event.AccountAnonymized;
import com.usac.jobseeker.auth.infrastructure.adapter.in.event.AccountAnonymizedConsumer;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

/** La API, la pantalla y el consumidor del ciclo de eliminación solo traducen. */
class AccountDeletionWebTest {

  private static final Instant REQUESTED = Instant.parse("2026-11-29T10:00:00Z");
  private static final Instant DUE = Instant.parse("2026-12-29T10:00:00Z");

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final List<RequestAccountDeletionCommand> requests = new ArrayList<>();

  private DeletionScheduled schedule(RequestAccountDeletionCommand command) {
    requests.add(command);
    return new DeletionScheduled(REQUESTED, DUE);
  }

  @Test
  void theApiAnswers202WithThePendingStatusAndBothDates() {
    var response = new AccountDeletionController(this::schedule).requestDeletion(principal);

    assertThat(response.getStatusCode().value()).isEqualTo(202);
    assertThat(response.getBody())
        .isEqualTo(
            new AccountDeletionController.DeletionRequestResponse(
                "PENDING_DELETION", REQUESTED.toString(), DUE.toString()));
    assertThat(requests).containsExactly(new RequestAccountDeletionCommand(new AccountId(caller)));
  }

  @Test
  void theScreenExplainsThenRecordsAndShowsTheDayOfAnonymization() {
    var screen = new AccountDeletionScreenController(this::schedule);
    var model = new ExtendedModelMap();

    assertThat(screen.confirm()).isEqualTo("auth/deletion");
    assertThat(screen.requestDeletion(principal, model)).isEqualTo("auth/deletion-requested");
    assertThat(model).containsEntry("anonymizationDay", "2026-12-29");
    assertThat(screen.alreadyRequested()).isEqualTo("auth/deletion-requested");
  }

  @Test
  void theConsumerErasesTheAccountOfTheEventAndOnlyThatEvent() {
    List<EraseClavarisIdentityCommand> erased = new ArrayList<>();
    var consumer = new AccountAnonymizedConsumer(erased::add);
    UUID account = UUID.randomUUID();

    consumer.consume(
        new OutboxEvent(
            UUID.randomUUID(),
            AccountAnonymized.AGGREGATE_TYPE,
            account,
            1,
            AccountAnonymized.EVENT_TYPE,
            1,
            AccountAnonymized.payload(new AccountId(account)),
            null));

    assertThat(erased).containsExactly(new EraseClavarisIdentityCommand(new AccountId(account)));
    assertThat(consumer.handles("account.anonymized")).isTrue();
    assertThat(consumer.handles("profile.anonymized")).isFalse();
    assertThat(consumer.name()).isEqualTo("auth-clavaris-identity-erasure");
  }

  // El evento es el primer intento: que quede pendiente no lo deja en la bandeja de muertos.
  @Test
  void aPendingErasureDoesNotFailTheEvent() {
    List<String> attempts = new ArrayList<>();
    var consumer =
        new AccountAnonymizedConsumer(
            command -> {
              attempts.add(command.account().toString());
              throw new com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity
                  .IdentityErasurePendingException(
                  com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity
                      .IdentityErasurePort.Outcome.UNAVAILABLE);
            });
    UUID account = UUID.randomUUID();
    OutboxEvent event =
        new OutboxEvent(
            UUID.randomUUID(),
            AccountAnonymized.AGGREGATE_TYPE,
            account,
            1,
            AccountAnonymized.EVENT_TYPE,
            1,
            "{}",
            null);

    consumer.consume(event);

    assertThat(attempts).containsExactly(account.toString());
  }
}
