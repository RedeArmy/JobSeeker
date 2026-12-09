package com.usac.jobseeker.ats.application.usecase.respondinvitation;

import com.usac.jobseeker.ats.application.support.InvitationStorePort;
import com.usac.jobseeker.ats.application.support.RecontactNoticePort;
import com.usac.jobseeker.ats.application.support.RecontactScopePort;
import com.usac.jobseeker.ats.application.usecase.submitapplication.SubmitApplicationCommand;
import com.usac.jobseeker.ats.application.usecase.submitapplication.SubmitApplicationUseCase;
import com.usac.jobseeker.ats.domain.model.RecontactInvitation;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). BR-VIS-10: aceptar **es
 * postular**, con las mismas reglas (CV vigente, datos obligatorios) y en la misma transacción; así
 * el contacto solo se ve en el proceso nuevo y porque el candidato quiso. Si la vacante dejó de ser
 * invitable (el reclutador se fue otra vez, o ya no recibe), `409`.
 */
public class RespondInvitationService implements RespondInvitationUseCase {

  private static final String USE_CASE = "respond_invitation";

  private final InvitationStorePort store;
  private final RecontactScopePort scope;
  private final SubmitApplicationUseCase submit;
  private final RecontactNoticePort notices;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;
  private final AuditPort audit;

  public RespondInvitationService(
      InvitationStorePort store,
      RecontactScopePort scope,
      SubmitApplicationUseCase submit,
      RecontactNoticePort notices,
      UseCaseMetricsPort metrics,
      Clock clock,
      AuditPort audit) {
    this.store = Objects.requireNonNull(store, "store");
    this.scope = Objects.requireNonNull(scope, "scope");
    this.submit = Objects.requireNonNull(submit, "submit");
    this.notices = Objects.requireNonNull(notices, "notices");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.audit = Objects.requireNonNull(audit, "audit");
  }

  @Override
  @Transactional
  public Optional<UUID> execute(RespondInvitationCommand command) {
    RecontactInvitation invitation =
        store
            .find(command.invitationId())
            .filter(i -> i.candidate().equals(command.candidate()))
            .filter(i -> i.status() == RecontactInvitation.Status.PENDING)
            .orElseThrow(
                () -> {
                  metrics.count(USE_CASE, "not_found");
                  return new NotFoundException();
                });
    if (!command.accept()) {
      decide(invitation, RecontactInvitation.Status.DECLINED, null);
      metrics.count(USE_CASE, "declined");
      return Optional.empty();
    }
    // Al aceptar se vuelve a comprobar con la regla de su origen: la de empresa para el recontacto
    // (BR-VIS-10) y, para un sugerido, que la vacante siga siendo suya y abierta (BR-VIS-12).
    boolean stillOpen =
        invitation.origin() == RecontactInvitation.Origin.SUGGESTION
            ? scope.canContactFor(invitation.recruiter(), invitation.jobPostingId())
            : scope.canInviteTo(invitation.recruiter(), invitation.jobPostingId());
    if (!stillOpen) {
      metrics.count(USE_CASE, "closed");
      throw new InvalidStateException();
    }
    UUID application =
        submit
            .execute(
                new SubmitApplicationCommand(
                    command.candidate(), invitation.jobPostingId(), null, command.form()))
            .applicationId();
    decide(invitation, RecontactInvitation.Status.ACCEPTED, application);
    notices.notify(invitation.recruiter(), "INVITATION_ACCEPTED");
    metrics.count(USE_CASE, "accepted");
    return Optional.of(application);
  }

  private void decide(
      RecontactInvitation invitation, RecontactInvitation.Status status, UUID application) {
    if (!store.decide(invitation.id(), status, application, clock.instant())) {
      throw new InvalidStateException();
    }
    audit.append(
        new AuditEntry(
            invitation.candidate(),
            "INVITATION_ANSWERED",
            "INVITATION",
            invitation.id(),
            Map.of("status", status.name())));
  }
}
