package com.usac.jobseeker.ats.infrastructure.adapter.in.event;

import com.usac.jobseeker.ats.application.usecase.eraseanswerfiles.EraseAnswerFilesUseCase;
import com.usac.jobseeker.ats.application.usecase.eraseapplicationanswers.EraseApplicationAnswersUseCase;
import com.usac.jobseeker.ats.application.usecase.eraseapplicationnotes.EraseApplicationNotesUseCase;
import com.usac.jobseeker.ats.application.usecase.erasefollowupanswers.EraseFollowUpAnswersCommand;
import com.usac.jobseeker.ats.application.usecase.erasefollowupanswers.EraseFollowUpAnswersUseCase;
import com.usac.jobseeker.ats.application.usecase.erasesavedcandidates.EraseSavedCandidatesUseCase;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.application.outbox.OutboxEventConsumer;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Al anonimizar un perfil (`profile.anonymized`, contrato de `cv`, tdd/cv-module.md §10.5) se
 * vacían sus respuestas a solicitudes de información (BR-DATA-05). El tipo se nombra aquí y no se
 * importa de `cv`, como hace `matching`. Vaciar es idempotente: no necesita `processed_events`.
 */
public class FollowUpAnswersErasureConsumer implements OutboxEventConsumer {

  private static final Logger LOG = LoggerFactory.getLogger(FollowUpAnswersErasureConsumer.class);
  private static final ObjectMapper JSON = JsonMapper.builder().build();
  private static final String EVENT_TYPE = "profile.anonymized";

  private final EraseFollowUpAnswersUseCase erase;
  private final EraseApplicationAnswersUseCase eraseForms;
  private final EraseAnswerFilesUseCase eraseFiles;
  private final EraseApplicationNotesUseCase eraseNotes;
  private final EraseSavedCandidatesUseCase eraseSaved;

  // Un solo consumidor para las respuestas y sus archivos: se vacían por el mismo motivo y cada
  // paso es idempotente, así que una reentrega no hace daño.
  public FollowUpAnswersErasureConsumer(
      EraseFollowUpAnswersUseCase erase,
      EraseApplicationAnswersUseCase eraseForms,
      EraseAnswerFilesUseCase eraseFiles,
      EraseApplicationNotesUseCase eraseNotes,
      EraseSavedCandidatesUseCase eraseSaved) {
    this.eraseSaved = eraseSaved;
    this.eraseNotes = eraseNotes;
    this.erase = erase;
    this.eraseForms = eraseForms;
    this.eraseFiles = eraseFiles;
  }

  @Override
  public String name() {
    return "ats-follow-up-erasure";
  }

  @Override
  public boolean handles(String eventType) {
    return EVENT_TYPE.equals(eventType);
  }

  @Override
  public void consume(OutboxEvent event) {
    Optional<AccountId> account = accountOf(event.payload());
    if (account.isEmpty()) {
      LOG.error("event=follow_up_erasure_invalid Evento de anonimización sin una cuenta válida");
      return;
    }
    erase.execute(new EraseFollowUpAnswersCommand(account.get()));
    eraseForms.execute(account.get());
    eraseFiles.execute(account.get());
    // REQ-R-02: las notas del reclutador hablan de la persona; se vacían igual (BR-DATA-05).
    eraseNotes.execute(account.get());
    eraseSaved.execute(account.get());
  }

  private static Optional<AccountId> accountOf(String payload) {
    try {
      return Optional.of(
          AccountId.fromSubject(JSON.readTree(payload).path("accountId").asString()));
    } catch (IllegalArgumentException | tools.jackson.core.JacksonException _) {
      return Optional.empty();
    }
  }
}
