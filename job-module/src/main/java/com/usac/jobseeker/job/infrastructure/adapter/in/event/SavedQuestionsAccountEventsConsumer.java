package com.usac.jobseeker.job.infrastructure.adapter.in.event;

import com.usac.jobseeker.auth.domain.event.AccountAnonymized;
import com.usac.jobseeker.auth.domain.event.CompanyMemberJoined;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.application.outbox.OutboxEventConsumer;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.erasepersonalsavedquestions.ErasePersonalSavedQuestionsUseCase;
import com.usac.jobseeker.job.application.usecase.movesavedquestionstocompany.MoveSavedQuestionsToCompanyCommand;
import com.usac.jobseeker.job.application.usecase.movesavedquestionstocompany.MoveSavedQuestionsToCompanyUseCase;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Las preguntas guardadas siguen a su cuenta (BR-APPQ-12): al entrar en una empresa pasan a ella y,
 * al anonimizar la cuenta, se borran las personales que queden. Los dos pasos son idempotentes, así
 * que un evento repetido o desordenado (ADR-0016) no hace daño.
 */
public class SavedQuestionsAccountEventsConsumer implements OutboxEventConsumer {

  private static final Logger LOG =
      LoggerFactory.getLogger(SavedQuestionsAccountEventsConsumer.class);
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final Set<String> HANDLED =
      Set.of(CompanyMemberJoined.EVENT_TYPE, AccountAnonymized.EVENT_TYPE);

  private final MoveSavedQuestionsToCompanyUseCase move;
  private final ErasePersonalSavedQuestionsUseCase erase;

  public SavedQuestionsAccountEventsConsumer(
      MoveSavedQuestionsToCompanyUseCase move, ErasePersonalSavedQuestionsUseCase erase) {
    this.move = move;
    this.erase = erase;
  }

  @Override
  public String name() {
    return "job-saved-questions";
  }

  @Override
  public boolean handles(String eventType) {
    return HANDLED.contains(eventType);
  }

  @Override
  public void consume(OutboxEvent event) {
    AccountId account = new AccountId(event.aggregateId());
    if (AccountAnonymized.EVENT_TYPE.equals(event.eventType())) {
      erase.execute(account);
      return;
    }
    try {
      UUID company = UUID.fromString(JSON.readTree(event.payload()).path("companyId").asString());
      move.execute(new MoveSavedQuestionsToCompanyCommand(account, company));
    } catch (IllegalArgumentException | JacksonException _) {
      // Una carga ilegible nunca mejorará con reintentos: se deja constancia y se da por hecha.
      LOG.error("event=company_join_event_invalid Evento de entrada a una empresa ilegible");
    }
  }
}
