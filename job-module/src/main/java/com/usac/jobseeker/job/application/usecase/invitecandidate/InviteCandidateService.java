package com.usac.jobseeker.job.application.usecase.invitecandidate;

import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.job.application.support.CandidateInvitationStorePort;
import com.usac.jobseeker.job.application.support.CandidateNoticePort;
import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.domain.model.CandidateInvitation;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.JobStatus;
import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Solo el dueño (BR-ELIG-11)
 * y solo sobre una vacante publicada: en otro estado nadie puede postular, así que invitar no
 * tendría efecto. No publica evento: nada lo consume y el score no cambia (BR-ELIG-06); el aviso al
 * candidato va por `auth`, que también lo envía por correo (ADR-0022).
 */
public class InviteCandidateService implements InviteCandidateUseCase {

  /** El aviso que `auth` guarda y envía (categoría `INVITATIONS`). */
  public static final String NOTICE_TYPE = "ELIGIBILITY_INVITATION";

  private static final String USE_CASE = "invite_candidate";

  private final CandidateInvitationStorePort invitations;
  private final JobChange change;
  private final Effects effects;
  private final Clock clock;
  private final Supplier<UUID> ids;

  /** Lo que la invitación produce fuera de su tabla. */
  public record Effects(CandidateNoticePort notices, AuditPort audit) {

    public Effects {
      Objects.requireNonNull(notices, "notices");
      Objects.requireNonNull(audit, "audit");
    }
  }

  public InviteCandidateService(
      CandidateInvitationStorePort invitations,
      JobChange change,
      Effects effects,
      Clock clock,
      Supplier<UUID> ids) {
    this.invitations = Objects.requireNonNull(invitations, "invitations");
    this.change = Objects.requireNonNull(change, "change");
    this.effects = Objects.requireNonNull(effects, "effects");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  @Override
  @Transactional
  public InvitedCandidate execute(InviteCandidateCommand command) {
    change.requireRecruiter(USE_CASE, command.owner());
    JobPosting posting =
        change.requireOwned(USE_CASE, command.owner(), new JobPostingId(command.jobPostingId()));
    // BR-ACCT-05: el reclutador no se invita a sí mismo a postular a lo suyo.
    if (posting.status() != JobStatus.PUBLISHED || command.candidate().equals(command.owner())) {
      throw change.failed(USE_CASE, "invalid_state", new InvalidStateException());
    }
    Optional<CandidateInvitation> current =
        invitations.findActive(posting.id(), command.candidateProfileId());
    if (current.isPresent()) {
      change.done(USE_CASE, "already");
      return new InvitedCandidate(current.get().id(), false);
    }
    CandidateInvitation invitation =
        new CandidateInvitation(
            ids.get(),
            posting.id(),
            command.candidate(),
            command.candidateProfileId(),
            command.owner(),
            clock.instant());
    if (!invitations.insert(invitation)) {
      // Otra petición la creó entre la lectura y la escritura: la vigente es la suya.
      change.done(USE_CASE, "already");
      return new InvitedCandidate(
          invitations
              .findActive(posting.id(), command.candidateProfileId())
              .map(CandidateInvitation::id)
              .orElse(invitation.id()),
          false);
    }
    effects.notices().notify(command.candidate(), NOTICE_TYPE);
    // Saltar las reglas es una decisión sensible del reclutador: queda auditada, sin datos del
    // candidato más allá de su cuenta como objetivo (BR-DATA-01).
    effects
        .audit()
        .append(
            new AuditEntry(
                command.owner(),
                "ELIGIBILITY_INVITATION_GRANTED",
                "ACCOUNT",
                command.candidate().value(),
                Map.of("posting", posting.id().value().toString())));
    change.done(USE_CASE, "invited");
    return new InvitedCandidate(invitation.id(), true);
  }
}
