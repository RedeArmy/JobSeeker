package com.usac.jobseeker.cv.application.usecase.hidereportedprofile;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.outbox.DomainEventPublisherPort;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.domain.event.CandidateDiscoverabilityChanged;
import com.usac.jobseeker.cv.domain.event.ProfileUpdated;
import java.time.Clock;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.MDC;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Retirar un perfil por
 * moderación **no** cambia la elección de descubribilidad de la persona ni su disponibilidad: solo
 * hace que la foto que `cv` entrega diga «no descubrible». Publica el mismo evento que un cambio de
 * descubribilidad para que `matching` lo saque de los sugeridos al instante, en la misma
 * transacción (ADR-0016). Idempotente: un perfil ya retirado no emite nada.
 */
public class HideReportedProfileService implements HideReportedProfileUseCase {

  private static final String USE_CASE = "hide_reported_profile";

  private final ProfileModerationStorePort moderation;
  private final DomainEventPublisherPort events;
  private final UseCaseMetricsPort metrics;
  private final Supplier<UUID> ids;
  private final Clock clock;

  public HideReportedProfileService(
      ProfileModerationStorePort moderation,
      DomainEventPublisherPort events,
      UseCaseMetricsPort metrics,
      Supplier<UUID> ids,
      Clock clock) {
    this.moderation = Objects.requireNonNull(moderation, "moderation");
    this.events = Objects.requireNonNull(events, "events");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public boolean execute(UUID candidateProfileId) {
    var hidden = moderation.hide(candidateProfileId, clock.instant());
    if (hidden.isEmpty()) {
      metrics.count(USE_CASE, "nothing");
      return false;
    }
    events.publish(
        new OutboxEvent(
            ids.get(),
            ProfileUpdated.CANDIDATE_AGGREGATE_TYPE,
            candidateProfileId,
            hidden.get().version(),
            CandidateDiscoverabilityChanged.EVENT_TYPE,
            OutboxEvent.FIRST_EVENT_VERSION,
            CandidateDiscoverabilityChanged.payload(
                new AccountId(hidden.get().accountId()), hidden.get().version()),
            MDC.get("traceId")));
    metrics.count(USE_CASE, "hidden");
    return true;
  }
}
