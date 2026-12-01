package com.usac.jobseeker.auth.infrastructure.adapter.in.event;

import com.usac.jobseeker.auth.application.usecase.unlinksurveyresponses.UnlinkSurveyResponsesCommand;
import com.usac.jobseeker.auth.application.usecase.unlinksurveyresponses.UnlinkSurveyResponsesUseCase;
import com.usac.jobseeker.auth.domain.event.AccountAnonymized;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.application.outbox.OutboxEventConsumer;
import com.usac.jobseeker.common.domain.model.AccountId;

/** BR-DATA-05: al anonimizar, las respuestas de encuesta dejan de apuntar a la cuenta. */
public class SurveyUnlinkConsumer implements OutboxEventConsumer {

  private final UnlinkSurveyResponsesUseCase unlink;

  public SurveyUnlinkConsumer(UnlinkSurveyResponsesUseCase unlink) {
    this.unlink = unlink;
  }

  @Override
  public String name() {
    return "auth-survey-unlink";
  }

  @Override
  public boolean handles(String eventType) {
    return AccountAnonymized.EVENT_TYPE.equals(eventType);
  }

  @Override
  public void consume(OutboxEvent event) {
    unlink.execute(new UnlinkSurveyResponsesCommand(new AccountId(event.aggregateId())));
  }
}
