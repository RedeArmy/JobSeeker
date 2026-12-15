package com.usac.jobseeker.ats.application.usecase.requestcandidatecontact;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.InvitationStorePort;
import com.usac.jobseeker.ats.application.support.RecontactNoticePort;
import com.usac.jobseeker.ats.application.support.RecontactScopePort;
import com.usac.jobseeker.ats.domain.model.RecontactInvitation;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.ContactDeniedException;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Reutiliza la invitación de
 * recontacto con otro origen: misma bandeja del candidato, mismo «aceptar es postular» (BR-VIS-13)
 * y una sola invitación por candidato y vacante, la envíe quien la envíe.
 *
 * <p>Una vacante que no es suya, no está publicada o no acepta postulaciones responde lo mismo que
 * un sugerido que no le corresponde (`404`): no se confirma nada.
 */
public class RequestCandidateContactService implements RequestCandidateContactUseCase {

  /** El aviso que `auth` guarda y envía (categoría `INVITATIONS`, ADR-0022). */
  static final String NOTICE_TYPE = "CONTACT_REQUEST";

  private static final String USE_CASE = "request_candidate_contact";

  private final ActorCapabilityPort capabilities;
  private final Reach reach;
  private final Writes writes;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;
  private final Supplier<UUID> ids;

  /** A quién puede llegar la solicitud y con qué cupo. */
  public record Reach(
      SuggestedCandidatePort suggested, RecontactScopePort scope, ContactQuota quota) {}

  /** Lo que la solicitud escribe. */
  public record Writes(InvitationStorePort store, RecontactNoticePort notices, AuditPort audit) {}

  public RequestCandidateContactService(
      ActorCapabilityPort capabilities,
      Reach reach,
      Writes writes,
      UseCaseMetricsPort metrics,
      Clock clock,
      Supplier<UUID> ids) {
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.reach = Objects.requireNonNull(reach, "reach");
    this.writes = Objects.requireNonNull(writes, "writes");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  @Override
  @Transactional
  public UUID execute(RequestCandidateContactCommand command) {
    if (!capabilities.isRecruiter(command.recruiter())) {
      metrics.count(USE_CASE, "forbidden");
      throw new ForbiddenCapabilityException();
    }
    if (!reach.scope().canContactFor(command.recruiter(), command.jobPostingId())) {
      metrics.count(USE_CASE, "not_found");
      throw new NotFoundException();
    }
    AccountId candidate =
        reach
            .suggested()
            .resolve(command.recruiter(), command.jobPostingId(), command.candidateProfileId());
    RecontactInvitation invitation =
        new RecontactInvitation(
            ids.get(),
            command.recruiter(),
            candidate,
            command.jobPostingId(),
            RecontactInvitation.Status.PENDING,
            clock.instant(),
            RecontactInvitation.Origin.SUGGESTION);
    if (writes.store().alreadyInProcess(candidate, command.jobPostingId())) {
      throw already();
    }
    ContactQuota.Admission admission = admit(command.recruiter(), candidate);
    if (!writes.store().insert(invitation)) {
      throw already();
    }
    reach.quota().record(admission, invitation.id());
    writes.notices().notify(candidate, NOTICE_TYPE);
    // Sin la cuenta del candidato en los detalles: el objetivo ya es la cuenta y el detalle solo
    // dice la vacante (BR-DATA-01).
    writes
        .audit()
        .append(
            new AuditEntry(
                command.recruiter(),
                "CONTACT_REQUESTED",
                "ACCOUNT",
                candidate.value(),
                Map.of("posting", command.jobPostingId().toString())));
    metrics.count(USE_CASE, "requested");
    return invitation.id();
  }

  private ContactQuota.Admission admit(AccountId recruiter, AccountId candidate) {
    try {
      return reach.quota().admit(recruiter, candidate);
    } catch (ContactDeniedException e) {
      metrics.count(
          USE_CASE,
          e.reason() == ContactDeniedException.Reason.QUOTA_EXCEEDED
              ? "quota_exceeded"
              : "unavailable_not_allowed");
      throw e;
    }
  }

  private InvalidStateException already() {
    metrics.count(USE_CASE, "already");
    return new InvalidStateException();
  }
}
