package com.usac.jobseeker.ats.application.usecase.requestfollowup;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.ApplicationStorePort;
import com.usac.jobseeker.ats.application.support.FollowUpStorePort;
import com.usac.jobseeker.ats.application.support.OwnedJobPort;
import com.usac.jobseeker.ats.application.support.RecontactNoticePort;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.ApplicationStatus;
import com.usac.jobseeker.ats.domain.model.FollowUpRequest;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Se autoriza por la vacante
 * de la postulación, como el resto del pipeline (BR-FUP-03): ajena o propia como candidato, no
 * existe. Solo sobre una postulación en curso; una terminada ya no se evalúa. Pedir no toca la
 * postulación (BR-FUP-05); el candidato recibe un aviso que también le llega por correo
 * (BR-FUP-04).
 */
public class RequestFollowUpService implements RequestFollowUpUseCase {

  /** El aviso que `auth` guarda y envía al candidato (categoría `APPLICATIONS`). */
  public static final String NOTICE_TYPE = "FOLLOW_UP_REQUEST";

  /** Pendientes a la vez por postulación: más sería usar la solicitud como un formulario nuevo. */
  public static final int MAX_PENDING = 3;

  private static final String USE_CASE = "request_follow_up";

  private final ActorCapabilityPort capabilities;
  private final OwnedJobPort jobs;
  private final ApplicationStorePort applications;
  private final Writes writes;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;
  private final Supplier<UUID> ids;

  /** Lo que la solicitud escribe. */
  public record Writes(FollowUpStorePort store, RecontactNoticePort notices, AuditPort audit) {

    public Writes {
      Objects.requireNonNull(store, "store");
      Objects.requireNonNull(notices, "notices");
      Objects.requireNonNull(audit, "audit");
    }
  }

  public RequestFollowUpService(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      ApplicationStorePort applications,
      Writes writes,
      UseCaseMetricsPort metrics,
      Clock clock,
      Supplier<UUID> ids) {
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.jobs = Objects.requireNonNull(jobs, "jobs");
    this.applications = Objects.requireNonNull(applications, "applications");
    this.writes = Objects.requireNonNull(writes, "writes");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  @Override
  @Transactional
  public UUID execute(RequestFollowUpCommand command) {
    if (!capabilities.isRecruiter(command.recruiter())) {
      throw failed("forbidden", new ForbiddenCapabilityException());
    }
    Application application =
        applications
            .findById(new ApplicationId(command.applicationId()))
            .filter(a -> !a.candidateAccountId().equals(command.recruiter()))
            .filter(a -> jobs.jobStatus(command.recruiter(), a.jobPostingId()).isPresent())
            .orElseThrow(() -> failed("not_found", new NotFoundException()));
    if (application.status() != ApplicationStatus.ACTIVE) {
      throw failed("invalid_state", new InvalidStateException());
    }
    if (writes.store().countPending(application.id()) >= MAX_PENDING) {
      throw failed(
          "too_many",
          new ValidationFailedException(List.of(new FieldViolation("pending", "TOO_MANY"))));
    }
    FollowUpRequest request =
        FollowUpRequest.create(
            ids.get(), application.id(), command.recruiter(), command.items(), clock.instant());
    writes.store().insert(request);
    writes.notices().notify(application.candidateAccountId(), NOTICE_TYPE);
    // Las preguntas pueden tener texto libre: la auditoría solo dice cuántas (BR-DATA-01).
    writes
        .audit()
        .append(
            new AuditEntry(
                command.recruiter(),
                "FOLLOW_UP_REQUESTED",
                "APPLICATION",
                application.id().value(),
                Map.of("items", String.valueOf(request.items().size()))));
    metrics.count(USE_CASE, "requested");
    return request.id();
  }

  private <E extends RuntimeException> E failed(String outcome, E error) {
    metrics.count(USE_CASE, outcome);
    return error;
  }
}
