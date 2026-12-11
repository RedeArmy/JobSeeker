package com.usac.jobseeker.job.infrastructure.adapter.in.scheduled;

import com.usac.jobseeker.job.application.usecase.runsavedjobsearchalerts.RunSavedJobSearchAlertsUseCase;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Dispara la revisión de las búsquedas guardadas (REQ-C-02). El `@Scheduled` vive aquí y no en el
 * caso de uso (ARCH-09). Cada hora: la frecuencia mínima de una alerta es de un día, y el
 * planificador arrienda el trabajo para que dos instancias no lo repitan (TD-072).
 */
public class RunSavedJobSearchAlertsJob {

  private static final Logger LOG = LoggerFactory.getLogger(RunSavedJobSearchAlertsJob.class);

  private final RunSavedJobSearchAlertsUseCase alerts;

  public RunSavedJobSearchAlertsJob(RunSavedJobSearchAlertsUseCase alerts) {
    this.alerts = Objects.requireNonNull(alerts, "alerts");
  }

  // Un fallo no debe tumbar el planificador: se registra y la hora siguiente se repite.
  @SuppressWarnings("PMD.AvoidCatchingGenericException")
  @Scheduled(
      initialDelayString = "${jobseeker.job.alerts.initial-delay:10m}",
      fixedDelayString = "${jobseeker.job.alerts.interval:1h}")
  public void run() {
    try {
      alerts.execute();
    } catch (RuntimeException failure) {
      LOG.error("event=saved_search_alerts_failed Falló la revisión de alertas", failure);
    }
  }
}
