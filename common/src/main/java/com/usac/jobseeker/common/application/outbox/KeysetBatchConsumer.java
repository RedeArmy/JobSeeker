package com.usac.jobseeker.common.application.outbox;

import java.util.Objects;
import java.util.UUID;

/**
 * Un consumidor que, al recibir su evento, recorre una tabla por tandas con {@link KeysetBatches}.
 * Las subclases solo dicen cómo se ejecuta una tanda; cada tanda es una transacción corta de su
 * caso de uso y debe ser idempotente, porque la bandeja reentrega el evento si el proceso cae.
 */
public abstract class KeysetBatchConsumer implements OutboxEventConsumer {

  private final String consumerName;
  private final String eventType;
  private final int batchSize;

  /**
   * @param name el nombre estable del consumidor en `processed_events`
   * @param eventType el único tipo de evento que atiende
   * @param batchSize filas por tanda
   */
  protected KeysetBatchConsumer(String name, String eventType, int batchSize) {
    this.consumerName = Objects.requireNonNull(name, "name");
    this.eventType = Objects.requireNonNull(eventType, "eventType");
    this.batchSize = batchSize;
  }

  /** Ejecuta una tanda que empieza después de `after` (nulo para empezar) con `limit` filas. */
  protected abstract KeysetBatches.Batch batch(UUID after, int limit);

  /** Recibe los totales del recorrido, para que cada módulo los registre con su propio log. */
  protected abstract void finished(KeysetBatches.Batch total);

  @Override
  public final String name() {
    return consumerName;
  }

  @Override
  public final boolean handles(String type) {
    return eventType.equals(type);
  }

  @Override
  public final void consume(OutboxEvent event) {
    KeysetBatches.Batch total =
        KeysetBatches.walk(batchSize, previous -> batch(previous.last(), batchSize));
    finished(total);
  }
}
