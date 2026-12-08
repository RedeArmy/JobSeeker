package com.usac.jobseeker.ats.application.usecase.respondinvitation;

import com.usac.jobseeker.ats.application.usecase.submitapplication.SubmittedForm;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/** El candidato acepta o rechaza una invitación suya (BR-VIS-10). */
public record RespondInvitationCommand(
    AccountId candidate, UUID invitationId, boolean accept, SubmittedForm form) {

  public RespondInvitationCommand {
    Objects.requireNonNull(candidate, "candidate");
    Objects.requireNonNull(invitationId, "invitationId");
  }

  /** Sin formulario: rechazar, o aceptar una vacante que se postula con un clic. */
  public RespondInvitationCommand(AccountId candidate, UUID invitationId, boolean accept) {
    this(candidate, invitationId, accept, null);
  }
}
