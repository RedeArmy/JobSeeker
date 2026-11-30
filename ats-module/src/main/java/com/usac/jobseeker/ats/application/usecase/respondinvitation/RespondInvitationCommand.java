package com.usac.jobseeker.ats.application.usecase.respondinvitation;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/** El candidato acepta o rechaza una invitación suya (BR-VIS-10). */
public record RespondInvitationCommand(AccountId candidate, UUID invitationId, boolean accept) {

  public RespondInvitationCommand {
    Objects.requireNonNull(candidate, "candidate");
    Objects.requireNonNull(invitationId, "invitationId");
  }
}
