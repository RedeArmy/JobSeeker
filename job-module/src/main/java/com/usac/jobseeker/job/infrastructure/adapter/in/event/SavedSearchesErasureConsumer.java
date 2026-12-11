package com.usac.jobseeker.job.infrastructure.adapter.in.event;

import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.application.outbox.OutboxEventConsumer;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.erasesavedjobsearches.EraseSavedJobSearchesUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

/**
 * Al anonimizar un perfil (`profile.anonymized`, contrato de `cv`) se borran sus búsquedas
 * guardadas (BR-DATA-05). El tipo se nombra aquí y no se importa de `cv`. Borrar es idempotente: no
 * necesita `processed_events`.
 */
public class SavedSearchesErasureConsumer implements OutboxEventConsumer {

  private static final Logger LOG = LoggerFactory.getLogger(SavedSearchesErasureConsumer.class);
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final EraseSavedJobSearchesUseCase erase;

  public SavedSearchesErasureConsumer(EraseSavedJobSearchesUseCase erase) {
    this.erase = erase;
  }

  @Override
  public String name() {
    return "job-saved-searches-erasure";
  }

  @Override
  public boolean handles(String eventType) {
    return "profile.anonymized".equals(eventType);
  }

  @Override
  public void consume(OutboxEvent event) {
    try {
      erase.execute(
          AccountId.fromSubject(JSON.readTree(event.payload()).path("accountId").asString()));
    } catch (IllegalArgumentException | tools.jackson.core.JacksonException _) {
      LOG.error(
          "event=saved_searches_erasure_invalid Evento de anonimización sin una cuenta válida");
    }
  }
}
