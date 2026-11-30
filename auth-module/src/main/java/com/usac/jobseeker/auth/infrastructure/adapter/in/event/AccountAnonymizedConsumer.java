package com.usac.jobseeker.auth.infrastructure.adapter.in.event;

import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.EraseClavarisIdentityCommand;
import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.EraseClavarisIdentityUseCase;
import com.usac.jobseeker.auth.domain.event.AccountAnonymized;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.application.outbox.OutboxEventConsumer;
import com.usac.jobseeker.common.domain.model.AccountId;

/**
 * La cascada a Clavaris (BR-DATA-06) va por la bandeja y no dentro del lote (D3 de
 * tdd/account-lifecycle.md): una excepción del caso de uso hace que el sondeador reintente con
 * espera creciente, y el caso de uso es idempotente. La cuenta es el agregado del evento, así que
 * no hace falta leer la carga.
 */
public class AccountAnonymizedConsumer implements OutboxEventConsumer {

  private final EraseClavarisIdentityUseCase erase;

  public AccountAnonymizedConsumer(EraseClavarisIdentityUseCase erase) {
    this.erase = erase;
  }

  @Override
  public String name() {
    return "auth-clavaris-identity-erasure";
  }

  @Override
  public boolean handles(String eventType) {
    return AccountAnonymized.EVENT_TYPE.equals(eventType);
  }

  @Override
  public void consume(OutboxEvent event) {
    erase.execute(new EraseClavarisIdentityCommand(new AccountId(event.aggregateId())));
  }
}
