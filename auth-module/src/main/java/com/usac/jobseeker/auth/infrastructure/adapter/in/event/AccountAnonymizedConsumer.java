package com.usac.jobseeker.auth.infrastructure.adapter.in.event;

import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.EraseClavarisIdentityCommand;
import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.EraseClavarisIdentityUseCase;
import com.usac.jobseeker.auth.application.usecase.eraseclavarisidentity.IdentityErasurePendingException;
import com.usac.jobseeker.auth.domain.event.AccountAnonymized;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.application.outbox.OutboxEventConsumer;
import com.usac.jobseeker.common.domain.model.AccountId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * La cascada a Clavaris (BR-DATA-06) va por la bandeja y no dentro del lote (D3 de
 * tdd/account-lifecycle.md): es el **primer** intento, a segundos de anonimizar. Si no sale, el
 * evento se da por entregado y quien insiste es el reintento programado, que sale del estado
 * guardado: la bandeja abandona tras unos minutos y la identidad quedaría sin borrar para siempre.
 * La cuenta es el agregado del evento, así que no hace falta leer la carga.
 */
public class AccountAnonymizedConsumer implements OutboxEventConsumer {

  private static final Logger LOG = LoggerFactory.getLogger(AccountAnonymizedConsumer.class);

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
    try {
      erase.execute(new EraseClavarisIdentityCommand(new AccountId(event.aggregateId())));
    } catch (IdentityErasurePendingException pending) {
      // Ya registrado por el caso de uso; lo retoma `retrypendingidentityerasures`.
      LOG.debug("event=identity_erasure_deferred {}", pending.getMessage());
    }
  }
}
