package com.usac.jobseeker.auth.infrastructure.adapter.in.event;

import com.usac.jobseeker.auth.application.usecase.sendnoticeemail.SendNoticeEmailCommand;
import com.usac.jobseeker.auth.application.usecase.sendnoticeemail.SendNoticeEmailUseCase;
import com.usac.jobseeker.auth.domain.event.AccountNoticeCreated;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.application.outbox.OutboxEventConsumer;

/**
 * Entrega por correo un aviso nuevo (ADR-0022). El agregado del evento es el propio aviso, así que
 * no hace falta leer la carga. Un fallo del proveedor sube y la bandeja reintenta con retroceso; el
 * resto de resultados son finales y se dan por entregados.
 */
public class SendNoticeEmailConsumer implements OutboxEventConsumer {

  private final SendNoticeEmailUseCase sendEmail;

  public SendNoticeEmailConsumer(SendNoticeEmailUseCase sendEmail) {
    this.sendEmail = sendEmail;
  }

  @Override
  public String name() {
    return "auth-send-notice-email";
  }

  @Override
  public boolean handles(String eventType) {
    return AccountNoticeCreated.EVENT_TYPE.equals(eventType);
  }

  @Override
  public void consume(OutboxEvent event) {
    sendEmail.execute(new SendNoticeEmailCommand(event.aggregateId()));
  }
}
