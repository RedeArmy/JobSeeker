package com.usac.jobseeker.ats.application.usecase.notifyapplicationupdate;

import com.usac.jobseeker.ats.application.support.ApplicationStorePort;
import com.usac.jobseeker.ats.application.support.RecontactNoticePort;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationStatus;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.idempotency.ProcessedEventsPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import java.util.Objects;
import java.util.Optional;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Marcar el evento y crear el
 * aviso van en la misma transacción: si el aviso falla, el evento sigue pendiente y se reintenta;
 * si ya se avisó, una entrega repetida no avisa dos veces.
 *
 * <p>El aviso es genérico: no lleva la vacante, la etapa ni el motivo (BR-TRACK-03). El detalle lo
 * ve el candidato en su tracker.
 */
public class NotifyApplicationUpdateService implements NotifyApplicationUpdateUseCase {

  /** Nombre con el que este consumidor se registra en `processed_events`. */
  public static final String CONSUMER = "ats-application-update-notice";

  /** El aviso que `auth` guarda y envía (categoría `APPLICATIONS`, ADR-0022). */
  static final String NOTICE_TYPE = "APPLICATION_UPDATED";

  private static final String USE_CASE = "notify_application_update";

  private final ProcessedEventsPort processedEvents;
  private final ApplicationStorePort applications;
  private final FeatureFlagsPort flags;
  private final RecontactNoticePort notices;
  private final UseCaseMetricsPort metrics;

  public NotifyApplicationUpdateService(
      ProcessedEventsPort processedEvents,
      ApplicationStorePort applications,
      FeatureFlagsPort flags,
      RecontactNoticePort notices,
      UseCaseMetricsPort metrics) {
    this.processedEvents = Objects.requireNonNull(processedEvents, "processedEvents");
    this.applications = Objects.requireNonNull(applications, "applications");
    this.flags = Objects.requireNonNull(flags, "flags");
    this.notices = Objects.requireNonNull(notices, "notices");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional
  public NotifyApplicationUpdateResult execute(NotifyApplicationUpdateCommand command) {
    NotifyApplicationUpdateResult result = decide(command);
    metrics.count(USE_CASE, result.name().toLowerCase(java.util.Locale.ROOT));
    return result;
  }

  private NotifyApplicationUpdateResult decide(NotifyApplicationUpdateCommand command) {
    if (!processedEvents.markProcessed(CONSUMER, command.eventId())) {
      return NotifyApplicationUpdateResult.DUPLICATE;
    }
    Optional<Application> found = applications.findById(command.applicationId());
    if (found.isEmpty()) {
      return NotifyApplicationUpdateResult.GONE;
    }
    Application application = found.get();
    // Se lee el estado actual (nivel disparado, ADR-0016): retirarse lo hace el candidato.
    if (application.status() == ApplicationStatus.WITHDRAWN) {
      return NotifyApplicationUpdateResult.OWN_ACTION;
    }
    // ADR-0033: la bandera se pregunta por la cuenta del candidato, para poder pilotarla.
    if (!flags.isEnabledFor(
        FeatureFlags.APPLICATION_UPDATE_NOTICES, application.candidateAccountId())) {
      return NotifyApplicationUpdateResult.DISABLED;
    }
    notices.notify(application.candidateAccountId(), NOTICE_TYPE);
    return NotifyApplicationUpdateResult.NOTIFIED;
  }
}
