package com.usac.jobseeker.auth.infrastructure.adapter.in.job;

import com.usac.jobseeker.auth.application.usecase.purgenotificationdeliveries.PurgeNotificationDeliveriesUseCase;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Dispara la purga de entregas de correo cerradas (TD-080). El `@Scheduled` vive aquí y no en el
 * caso de uso (ARCH-09). Una vez al día: la retención se mide en meses.
 */
public class NotificationDeliveriesRetentionJob {

  private static final Logger LOG =
      LoggerFactory.getLogger(NotificationDeliveriesRetentionJob.class);

  private final PurgeNotificationDeliveriesUseCase purge;

  public NotificationDeliveriesRetentionJob(PurgeNotificationDeliveriesUseCase purge) {
    this.purge = Objects.requireNonNull(purge, "purge");
  }

  // Un fallo (la base no responde) no debe tumbar el planificador: se registra y mañana se repite.
  @SuppressWarnings("PMD.AvoidCatchingGenericException")
  @Scheduled(cron = "${jobseeker.auth.notifications.delivery-purge-cron:0 20 3 * * *}")
  public void run() {
    try {
      purge.execute();
    } catch (RuntimeException failure) {
      LOG.error("event=notification_deliveries_purge_failed Falló la purga de entregas", failure);
    }
  }
}
