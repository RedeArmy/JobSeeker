package com.usac.jobseeker.common.application.outbox;

import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * Recorre una tabla por tandas, por clave y no con `OFFSET`, desde un consumidor de la bandeja.
 * Cada tanda es una transacción corta del caso de uso; si el proceso cae a mitad, la bandeja
 * reentrega el evento y se recorre de nuevo, así que el paso debe ser idempotente.
 */
public final class KeysetBatches {

  private KeysetBatches() {}

  /**
   * Lo que dejó una tanda, o la suma de todas.
   *
   * @param last la última clave leída, desde donde sigue la próxima; nula si no hubo filas
   * @param scanned filas leídas; menos que el límite significa que no quedan
   * @param changed filas que cambiaron
   */
  public record Batch(UUID last, int scanned, int changed) {}

  /**
   * Pide tandas desde la última clave mientras vengan llenas y devuelve los totales.
   *
   * @param limit el tamaño de tanda que usa el paso
   * @param step ejecuta una tanda que empieza después de la clave dada (nula para empezar)
   */
  public static Batch walk(int limit, UnaryOperator<Batch> step) {
    Batch batch = new Batch(null, 0, 0);
    int scanned = 0;
    int changed = 0;
    do {
      batch = step.apply(batch);
      scanned += batch.scanned();
      changed += batch.changed();
    } while (batch.scanned() == limit);
    return new Batch(batch.last(), scanned, changed);
  }
}
