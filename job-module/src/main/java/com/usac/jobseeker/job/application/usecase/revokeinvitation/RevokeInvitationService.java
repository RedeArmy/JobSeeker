package com.usac.jobseeker.job.application.usecase.revokeinvitation;

import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.job.application.support.CandidateInvitationStorePort;
import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.domain.model.CandidateInvitation;
import com.usac.jobseeker.job.domain.model.JobPosting;
import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). No es retroactivo
 * (BR-ELIG-13): la postulación ya enviada sigue en el pipeline; desde ahora las reglas vuelven a
 * aplicarse a ese candidato. No se avisa al candidato: no tiene nada que hacer al respecto.
 */
public class RevokeInvitationService implements RevokeInvitationUseCase {

  private static final String USE_CASE = "revoke_invitation";

  private final CandidateInvitationStorePort invitations;
  private final JobChange change;
  private final AuditPort audit;
  private final Clock clock;

  public RevokeInvitationService(
      CandidateInvitationStorePort invitations, JobChange change, AuditPort audit, Clock clock) {
    this.invitations = Objects.requireNonNull(invitations, "invitations");
    this.change = Objects.requireNonNull(change, "change");
    this.audit = Objects.requireNonNull(audit, "audit");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public void execute(RevokeInvitationCommand command) {
    change.requireRecruiter(USE_CASE, command.owner());
    JobPosting posting = change.requireOwned(USE_CASE, command.owner(), command.jobPostingId());
    CandidateInvitation invitation =
        invitations
            .findActive(posting.id(), command.candidateProfileId())
            .orElseThrow(() -> change.failed(USE_CASE, "not_found", new NotFoundException()));
    if (!invitations.revoke(invitation.id(), clock.instant())) {
      throw change.failed(USE_CASE, "not_found", new NotFoundException());
    }
    audit.append(
        new AuditEntry(
            command.owner(),
            "ELIGIBILITY_INVITATION_REVOKED",
            "ACCOUNT",
            invitation.candidate().value(),
            Map.of("posting", posting.id().value().toString())));
    change.done(USE_CASE, "revoked");
  }
}
