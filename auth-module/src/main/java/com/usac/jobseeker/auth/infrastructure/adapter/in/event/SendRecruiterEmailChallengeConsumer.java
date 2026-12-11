package com.usac.jobseeker.auth.infrastructure.adapter.in.event;

import com.usac.jobseeker.auth.application.usecase.sendrecruiteremailchallenge.SendRecruiterEmailChallengeUseCase;
import com.usac.jobseeker.auth.domain.event.RecruiterEmailChallengeRequested;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.application.outbox.OutboxEventConsumer;

/**
 * Envía el correo de un desafío pedido (ADR-0029 enmienda 1). El agregado del evento es el propio
 * desafío, así que no hace falta leer la carga. Un fallo del proveedor sube y la bandeja reintenta
 * con retroceso; el resto de resultados son finales y se dan por entregados.
 */
public class SendRecruiterEmailChallengeConsumer implements OutboxEventConsumer {

  private final SendRecruiterEmailChallengeUseCase send;

  public SendRecruiterEmailChallengeConsumer(SendRecruiterEmailChallengeUseCase send) {
    this.send = send;
  }

  @Override
  public String name() {
    return "auth-send-recruiter-email-challenge";
  }

  @Override
  public boolean handles(String eventType) {
    return RecruiterEmailChallengeRequested.EVENT_TYPE.equals(eventType);
  }

  @Override
  public void consume(OutboxEvent event) {
    send.execute(event.aggregateId());
  }
}
