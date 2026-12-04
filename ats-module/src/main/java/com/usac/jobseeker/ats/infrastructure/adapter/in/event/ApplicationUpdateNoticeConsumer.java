package com.usac.jobseeker.ats.infrastructure.adapter.in.event;

import com.usac.jobseeker.ats.application.usecase.notifyapplicationupdate.NotifyApplicationUpdateCommand;
import com.usac.jobseeker.ats.application.usecase.notifyapplicationupdate.NotifyApplicationUpdateService;
import com.usac.jobseeker.ats.application.usecase.notifyapplicationupdate.NotifyApplicationUpdateUseCase;
import com.usac.jobseeker.ats.domain.event.ApplicationEvents;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.application.outbox.OutboxEventConsumer;

/**
 * Cada cambio de estado de una postulación llega al candidato como aviso (BR-TRACK-02, ADR-0022).
 * El agregado del evento es la postulación, así que no hace falta leer la carga.
 */
public class ApplicationUpdateNoticeConsumer implements OutboxEventConsumer {

  private final NotifyApplicationUpdateUseCase notify;

  public ApplicationUpdateNoticeConsumer(NotifyApplicationUpdateUseCase notify) {
    this.notify = notify;
  }

  @Override
  public String name() {
    return NotifyApplicationUpdateService.CONSUMER;
  }

  @Override
  public boolean handles(String eventType) {
    return ApplicationEvents.STATUS_CHANGED.equals(eventType);
  }

  @Override
  public void consume(OutboxEvent event) {
    notify.execute(
        new NotifyApplicationUpdateCommand(event.id(), new ApplicationId(event.aggregateId())));
  }
}
