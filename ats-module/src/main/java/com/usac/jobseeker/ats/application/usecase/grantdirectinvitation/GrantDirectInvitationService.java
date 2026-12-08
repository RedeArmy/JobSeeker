package com.usac.jobseeker.ats.application.usecase.grantdirectinvitation;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.SuggestedCandidatePort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). A quién se puede invitar es
 * la misma pregunta que para pedir contacto (BR-VIS-12): un perfil que se le mostró como sugerido
 * para esta vacante y sigue descubrible; cualquier otro responde `404` sin confirmar nada. Lo
 * resuelve `matching`; guardar la invitación y avisar es de `job`.
 */
public class GrantDirectInvitationService implements GrantDirectInvitationUseCase {

  private static final String USE_CASE = "grant_direct_invitation";

  private final ActorCapabilityPort capabilities;
  private final SuggestedCandidatePort suggested;
  private final DirectInvitationPort invitations;
  private final UseCaseMetricsPort metrics;

  public GrantDirectInvitationService(
      ActorCapabilityPort capabilities,
      SuggestedCandidatePort suggested,
      DirectInvitationPort invitations,
      UseCaseMetricsPort metrics) {
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.suggested = Objects.requireNonNull(suggested, "suggested");
    this.invitations = Objects.requireNonNull(invitations, "invitations");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional
  public GrantedInvitation execute(GrantDirectInvitationCommand command) {
    if (!capabilities.isRecruiter(command.recruiter())) {
      metrics.count(USE_CASE, "forbidden");
      throw new ForbiddenCapabilityException();
    }
    AccountId candidate =
        suggested.resolve(
            command.recruiter(), command.jobPostingId(), command.candidateProfileId());
    GrantedInvitation granted =
        invitations.invite(
            command.recruiter(), command.jobPostingId(), candidate, command.candidateProfileId());
    metrics.count(USE_CASE, granted.created() ? "invited" : "already");
    return granted;
  }
}
