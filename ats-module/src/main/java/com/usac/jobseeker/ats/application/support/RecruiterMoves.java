package com.usac.jobseeker.ats.application.support;

import com.usac.jobseeker.ats.domain.event.ApplicationEvents;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.outbox.DomainEventPublisherPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.InvalidTransitionException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * El flujo que comparten los movimientos del reclutador (cambiar de etapa, decidir, reabrir), para
 * que la autorización y la concurrencia vivan en un solo sitio (tdd/ats-tracker-modules.md §3.1 y
 * §6):
 *
 * <ol>
 *   <li>la capacidad de reclutador;
 *   <li>la postulación de una vacante **propia** y no eliminada, o no existe (`404`, regla 1);
 *   <li>el estado de la vacante permite el movimiento, o `INVALID_STATE`;
 *   <li>la versión que el reclutador leyó es la guardada, o `STALE_STATE`;
 *   <li>el movimiento del dominio, que decide si es válido;
 *   <li>el compare-and-set con su historial, y el evento en la misma transacción.
 * </ol>
 *
 * Debe llamarse dentro de la transacción del caso de uso.
 */
public final class RecruiterMoves {

  private static final Logger LOG = LoggerFactory.getLogger(RecruiterMoves.class);

  private final ActorCapabilityPort capabilities;
  private final OwnedJobPort jobs;
  private final ApplicationStorePort store;
  private final DomainEventPublisherPort events;
  private final AuditPort audit;
  private final UseCaseMetricsPort metrics;
  private final Supplier<UUID> ids;
  private final Clock clock;

  /**
   * Lo que un movimiento hace sobre la postulación, con el identificador y el instante del cambio.
   */
  @FunctionalInterface
  public interface Move {
    Application.Transition apply(Application application, UUID changeId, Instant now);
  }

  public RecruiterMoves(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      ApplicationStorePort store,
      Records records,
      UseCaseMetricsPort metrics,
      Supplier<UUID> ids,
      Clock clock) {
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.jobs = Objects.requireNonNull(jobs, "jobs");
    this.store = Objects.requireNonNull(store, "store");
    this.events = Objects.requireNonNull(records.events(), "events");
    this.audit = Objects.requireNonNull(records.audit(), "audit");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  /** Lo que queda de cada movimiento: el evento y la auditoría. */
  public record Records(DomainEventPublisherPort events, AuditPort audit) {}

  /**
   * Aplica el movimiento y devuelve la postulación nueva, ya guardada con su historial y su evento.
   *
   * @param jobAllows si el estado de la vacante permite este movimiento
   */
  public Application move(
      String useCase,
      AccountId recruiter,
      UUID applicationId,
      long expectedVersion,
      Predicate<String> jobAllows,
      Move move) {
    Application current = authorize(useCase, recruiter, applicationId, expectedVersion, jobAllows);
    return apply(useCase, recruiter, current, expectedVersion, move);
  }

  /**
   * Los pasos 1 a 4 del flujo: devuelve la postulación si quien llama puede moverla y leyó la
   * versión vigente. Lo usa quien necesita decidir antes de mover (p. ej. asignar un estado interno
   * sin cambiar de columna).
   */
  public Application authorize(
      String useCase,
      AccountId recruiter,
      UUID applicationId,
      long expectedVersion,
      Predicate<String> jobAllows) {
    if (!capabilities.isRecruiter(recruiter)) {
      throw failed(useCase, "forbidden", new ForbiddenCapabilityException());
    }
    // BR-ACCT-05: la propia no existe para quien la envió, aunque ahora la vacante sea suya.
    Application current =
        store
            .findById(new ApplicationId(applicationId))
            .filter(a -> !a.candidateAccountId().equals(recruiter))
            .orElseThrow(() -> failed(useCase, "not_found", new NotFoundException()));
    String jobStatus =
        jobs.jobStatus(recruiter, current.jobPostingId())
            .orElseThrow(() -> failed(useCase, "not_found", new NotFoundException()));
    if (!jobAllows.test(jobStatus)) {
      throw failed(useCase, "invalid_state", new InvalidStateException());
    }
    // La versión leída se compara antes de moverse: si otro cambio llegó, el reclutador está
    // decidiendo sobre algo que ya no es lo que ve.
    if (current.version() != expectedVersion) {
      throw failed(useCase, "stale", new StaleStateException());
    }
    return current;
  }

  private Application apply(
      String useCase, AccountId recruiter, Application current, long expectedVersion, Move move) {
    UUID applicationId = current.id().value();
    Application.Transition transition;
    try {
      transition = move.apply(current, ids.get(), clock.instant());
    } catch (InvalidTransitionException invalid) {
      throw failed(useCase, "invalid_transition", invalid);
    } catch (ValidationFailedException invalid) {
      throw failed(useCase, "invalid", invalid);
    }
    if (!store.updateIfVersion(transition.application(), transition.change(), expectedVersion)) {
      throw failed(useCase, "stale", new StaleStateException());
    }
    events.publish(
        ApplicationOutbox.event(
            ids.get(), transition.application(), ApplicationEvents.STATUS_CHANGED));
    // REQ-P-04: quién movió qué, en la misma transacción que el cambio.
    audit.append(
        new AuditEntry(
            recruiter,
            "APPLICATION_STATUS_CHANGED",
            "APPLICATION",
            applicationId,
            Map.of(
                "status", transition.application().status().name(),
                "stage", transition.application().stage().name())));
    LOG.info("event=application_status_changed use_case={} Postulación modificada", useCase);
    return transition.application();
  }

  /** Cuenta un resultado del caso de uso. */
  public void done(String useCase, String outcome) {
    metrics.count(useCase, outcome);
  }

  private <E extends RuntimeException> E failed(String useCase, String outcome, E error) {
    metrics.count(useCase, outcome);
    return error;
  }
}
