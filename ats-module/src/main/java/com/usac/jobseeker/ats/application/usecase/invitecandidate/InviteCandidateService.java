package com.usac.jobseeker.ats.application.usecase.invitecandidate;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.InvitationStorePort;
import com.usac.jobseeker.ats.application.support.PastCandidates;
import com.usac.jobseeker.ats.application.support.RecontactNoticePort;
import com.usac.jobseeker.ats.application.support.RecontactScopePort;
import com.usac.jobseeker.ats.domain.model.RecontactInvitation;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). La vacante debe ser de la
 * empresa actual y el candidato uno de sus procesos anteriores que hoy se deje contactar; si no, lo
 * mismo que un identificador inexistente (`404`), para no confirmar nada de quien no corresponde.
 * Quien ya está en ese proceso o ya fue invitado no recibe otra (`409`).
 */
public class InviteCandidateService implements InviteCandidateUseCase {

  private static final String USE_CASE = "invite_candidate";

  private final ActorCapabilityPort capabilities;
  private final Targets targets;
  private final Writes writes;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;
  private final Supplier<UUID> ids;

  public InviteCandidateService(
      ActorCapabilityPort capabilities,
      Targets targets,
      Writes writes,
      UseCaseMetricsPort metrics,
      Clock clock,
      Supplier<UUID> ids) {
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.targets = Objects.requireNonNull(targets, "targets");
    this.writes = Objects.requireNonNull(writes, "writes");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  @Override
  @Transactional
  public UUID execute(InviteCandidateCommand command) {
    if (!capabilities.isRecruiter(command.recruiter())) {
      metrics.count(USE_CASE, "forbidden");
      throw new ForbiddenCapabilityException();
    }
    if (!targets.scope().canInviteTo(command.recruiter(), command.jobPostingId())
        || !targets.past().of(command.recruiter()).containsKey(command.candidate())) {
      metrics.count(USE_CASE, "not_found");
      throw new NotFoundException();
    }
    RecontactInvitation invitation =
        new RecontactInvitation(
            ids.get(),
            command.recruiter(),
            command.candidate(),
            command.jobPostingId(),
            RecontactInvitation.Status.PENDING,
            clock.instant());
    if (writes.store().alreadyInProcess(command.candidate(), command.jobPostingId())
        || !writes.store().insert(invitation)) {
      metrics.count(USE_CASE, "already");
      throw new InvalidStateException();
    }
    writes.notices().notify(command.candidate(), "RECONTACT_INVITATION");
    writes
        .audit()
        .append(
            new AuditEntry(
                command.recruiter(),
                "CANDIDATE_INVITED",
                "ACCOUNT",
                command.candidate().value(),
                Map.of("posting", command.jobPostingId().toString())));
    metrics.count(USE_CASE, "invited");
    return invitation.id();
  }

  /** A qué vacante y a quién se puede invitar. */
  public record Targets(RecontactScopePort scope, PastCandidates past) {}

  /** Lo que la invitación escribe. */
  public record Writes(InvitationStorePort store, RecontactNoticePort notices, AuditPort audit) {}
}
