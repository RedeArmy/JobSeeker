package com.usac.jobseeker.cv.application.usecase.restorereportedprofile;

import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.outbox.DomainEventPublisherPort;
import com.usac.jobseeker.common.application.security.OperatorPolicyPort;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.cv.application.support.DiscoverabilityEvents;
import com.usac.jobseeker.cv.application.usecase.hidereportedprofile.ProfileModerationStorePort;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). TD-089: el camino de vuelta
 * de un retiro por moderación (BR-MOD-05). Solo un operador lo hace; para quien no lo es la ruta no
 * existe (`404`), como las demás de la plataforma. Quitar el retiro devuelve el perfil a lo que la
 * persona eligió: si ella lo había puesto no descubrible, sigue así. Queda en la auditoría
 * (REQ-P-04) quién lo devolvió, en la misma transacción que el cambio y que el evento para
 * `matching`.
 */
public class RestoreReportedProfileService implements RestoreReportedProfileUseCase {

  private static final String USE_CASE = "restore_reported_profile";

  private final OperatorPolicyPort operators;
  private final ProfileModerationStorePort moderation;
  private final DomainEventPublisherPort events;
  private final AuditPort audit;
  private final UseCaseMetricsPort metrics;
  private final Supplier<UUID> ids;

  public RestoreReportedProfileService(
      OperatorPolicyPort operators,
      ProfileModerationStorePort moderation,
      DomainEventPublisherPort events,
      AuditPort audit,
      UseCaseMetricsPort metrics,
      Supplier<UUID> ids) {
    this.operators = Objects.requireNonNull(operators, "operators");
    this.moderation = Objects.requireNonNull(moderation, "moderation");
    this.events = Objects.requireNonNull(events, "events");
    this.audit = Objects.requireNonNull(audit, "audit");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  @Override
  @Transactional
  public boolean execute(RestoreReportedProfileCommand command) {
    if (!operators.isOperator(command.operator())) {
      metrics.count(USE_CASE, "not_operator");
      throw new NotFoundException();
    }
    var restored = moderation.restore(command.candidateProfileId());
    if (restored.isEmpty()) {
      metrics.count(USE_CASE, "nothing");
      return false;
    }
    events.publish(
        DiscoverabilityEvents.changed(
            ids.get(),
            command.candidateProfileId(),
            restored.get().accountId(),
            restored.get().version()));
    audit.append(
        new AuditEntry(
            command.operator(),
            "PROFILE_RESTORED_TO_SUGGESTIONS",
            "CANDIDATE_PROFILE",
            command.candidateProfileId(),
            Map.of()));
    metrics.count(USE_CASE, "restored");
    return true;
  }
}
