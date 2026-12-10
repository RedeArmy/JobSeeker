package com.usac.jobseeker.auth.application.usecase.purgenotificationdeliveries;

import com.usac.jobseeker.auth.application.support.NotificationDeliveryStorePort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). `notification_deliveries`
 * guarda una fila por aviso y canal y no tenía purga: crecía sin límite con un identificador de
 * cuenta por fila. Solo se borran las entregas ya cerradas (`SENT` o `SKIPPED`): una `PENDING`
 * sigue esperando a la bandeja, por vieja que sea. Por tandas y sin transacción propia, como las
 * demás purgas de retención: cada tanda confirma sola y una pasada interrumpida no deshace lo
 * hecho.
 */
public class PurgeNotificationDeliveriesService implements PurgeNotificationDeliveriesUseCase {

  private static final Logger LOG =
      LoggerFactory.getLogger(PurgeNotificationDeliveriesService.class);
  private static final String USE_CASE = "purge_notification_deliveries";

  private final NotificationDeliveryStorePort deliveries;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;
  private final Duration retention;
  private final int batchSize;
  private final int maxBatches;

  public PurgeNotificationDeliveriesService(
      NotificationDeliveryStorePort deliveries,
      UseCaseMetricsPort metrics,
      Clock clock,
      Duration retention,
      int batchSize,
      int maxBatches) {
    this.deliveries = Objects.requireNonNull(deliveries, "deliveries");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.retention = Objects.requireNonNull(retention, "retention");
    if (retention.isZero() || retention.isNegative()) {
      throw new IllegalArgumentException("la retención debe ser positiva");
    }
    if (batchSize <= 0 || maxBatches <= 0) {
      throw new IllegalArgumentException("el tamaño y el número de tandas deben ser positivos");
    }
    this.batchSize = batchSize;
    this.maxBatches = maxBatches;
  }

  @Override
  public int execute() {
    Instant cutoff = clock.instant().minus(retention);
    int total = 0;
    for (int batch = 0; batch < maxBatches; batch++) {
      int purged = deliveries.purgeClosedBefore(cutoff, batchSize);
      total += purged;
      if (purged < batchSize) {
        break;
      }
    }
    metrics.count(USE_CASE, total == 0 ? "none" : "purged");
    LOG.info(
        "event=notification_deliveries_purged purged={} Purga de entregas de correo cerradas",
        total);
    return total;
  }
}
