package com.usac.jobseeker.ats.infrastructure.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.ats.application.usecase.erasefollowupanswers.EraseFollowUpAnswersCommand;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** BR-DATA-05: anonimizar un perfil vacía sus respuestas; un evento roto no borra nada. */
class FollowUpAnswersErasureConsumerTest {

  private final List<EraseFollowUpAnswersCommand> erased = new ArrayList<>();
  private final List<AccountId> formsErased = new ArrayList<>();
  private final List<AccountId> filesErased = new ArrayList<>();
  private final List<AccountId> notesErased = new ArrayList<>();
  private final List<AccountId> savedErased = new ArrayList<>();
  private final FollowUpAnswersErasureConsumer consumer =
      new FollowUpAnswersErasureConsumer(
          erased::add, formsErased::add, filesErased::add, notesErased::add, savedErased::add);

  @Test
  void itHandlesOnlyTheAnonymizationEvent() {
    assertThat(consumer.name()).isEqualTo("ats-follow-up-erasure");
    assertThat(consumer.handles("profile.anonymized")).isTrue();
    assertThat(consumer.handles("profile.updated")).isFalse();
  }

  @Test
  void itErasesTheAnswersOfTheAnonymizedAccount() {
    UUID account = UUID.randomUUID();
    consumer.consume(event("{\"accountId\":\"" + account + "\"}"));
    assertThat(erased).containsExactly(new EraseFollowUpAnswersCommand(new AccountId(account)));
    // Las del formulario de postulación también (TDD de ats y tracker §10.6).
    assertThat(formsErased).containsExactly(new AccountId(account));
    // Y los archivos que subió para responder (BR-DATA-05, ADR-0021 §6).
    assertThat(filesErased).containsExactly(new AccountId(account));
    // Y las notas internas del reclutador sobre sus postulaciones (REQ-R-02).
    assertThat(notesErased).containsExactly(new AccountId(account));
    assertThat(savedErased).containsExactly(new AccountId(account));
  }

  @Test
  void anInvalidPayloadErasesNothing() {
    consumer.consume(event("{\"accountId\":\"no-es-uuid\"}"));
    consumer.consume(event("{no es json"));
    assertThat(erased).isEmpty();
    assertThat(formsErased).isEmpty();
    assertThat(notesErased).isEmpty();
  }

  private static OutboxEvent event(String payload) {
    return new OutboxEvent(
        UUID.randomUUID(), "profile", UUID.randomUUID(), 1, "profile.anonymized", 1, payload, "t");
  }
}
