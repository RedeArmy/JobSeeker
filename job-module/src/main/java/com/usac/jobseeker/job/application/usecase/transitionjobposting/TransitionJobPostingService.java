package com.usac.jobseeker.job.application.usecase.transitionjobposting;

import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.application.support.JobPostingView;
import com.usac.jobseeker.job.application.support.PublishingGate;
import com.usac.jobseeker.job.application.support.ScheduledTransitionStorePort;
import com.usac.jobseeker.job.domain.event.JobPostingEvents;
import com.usac.jobseeker.job.domain.model.Initiator;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobRequirement;
import com.usac.jobseeker.job.domain.model.JobRequirements;
import com.usac.jobseeker.job.domain.model.JobStatus;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Toda transición es
 * *compare-and-set* sobre la versión: el primero gana y el otro recibe `STALE_STATE`, que es lo que
 * hará seguras a la vez la acción manual y los lotes de la Ola 3. Aquí el iniciador es siempre el
 * dueño: archivar es del sistema (BR-JOB-14) y por esta puerta no se puede pedir.
 */
public class TransitionJobPostingService implements TransitionJobPostingUseCase {

  private static final String USE_CASE = "transition_job_posting";

  private final JobChange change;
  private final PublishingGate gate;
  private final Clock clock;

  private final AuditPort audit;
  private final ScheduledTransitionStorePort schedules;

  public TransitionJobPostingService(
      JobChange change,
      PublishingGate gate,
      Clock clock,
      AuditPort audit,
      ScheduledTransitionStorePort schedules) {
    this.change = Objects.requireNonNull(change, "change");
    this.gate = Objects.requireNonNull(gate, "gate");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.audit = Objects.requireNonNull(audit, "audit");
    this.schedules = Objects.requireNonNull(schedules, "schedules");
  }

  @Override
  @Transactional
  public JobPostingView execute(TransitionJobPostingCommand command) {
    change.requireRecruiter(USE_CASE, command.owner());
    JobPosting current = change.requireOwned(USE_CASE, command.owner(), command.id());
    change.requireVersion(USE_CASE, current, command.expectedVersion());
    List<JobRequirement> requirements = change.requirementsOf(current.id());
    JobPosting moved =
        change.guarded(
            USE_CASE,
            () ->
                current.transition(
                    command.to(),
                    Initiator.OWNER,
                    JobRequirements.satisfiesPublication(requirements),
                    clock.instant()));
    // Pasar a publicada, desde borrador o reabriendo, cruza la puerta de la confianza (REQ-R-10);
    // se
    // comprueba después de que la transición sea válida, para no revelar el tope si ya era un
    // error.
    if (moved.status() == JobStatus.PUBLISHED) {
      change.guarded(
          USE_CASE,
          () -> {
            gate.requireAllowed(command.owner());
            return moved;
          });
    }
    change.save(USE_CASE, moved, command.expectedVersion());
    // BR-JOB-17: hacerlo a mano anula lo que estaba programado hacia ese mismo destino.
    schedules.cancelPendingTo(moved.id(), moved.status(), clock.instant());
    // Publicar es la puerta del score (§5, regla 6): `matching` solo se entera por estos eventos.
    change.publish(moved, eventFor(current.status(), moved.status()));
    // REQ-P-04: quién cambió el estado de la vacante, en la misma transacción.
    audit.append(
        new AuditEntry(
            command.owner(),
            "JOB_POSTING_STATUS_CHANGED",
            "JOB_POSTING",
            command.id().value(),
            Map.of("from", current.status().name(), "to", moved.status().name())));
    change.done(USE_CASE, moved.status().name().toLowerCase(java.util.Locale.ROOT));
    return new JobPostingView(moved, requirements, true);
  }

  // Visible al paquete para probar las ramas que el dueño no alcanza por esta puerta (archivar es
  // del
  // sistema, y ninguna transición vuelve a borrador): la tabla de eventos queda completa y probada.
  static String eventFor(JobStatus from, JobStatus to) {
    return JobPostingEvents.forTransition(from, to);
  }
}
