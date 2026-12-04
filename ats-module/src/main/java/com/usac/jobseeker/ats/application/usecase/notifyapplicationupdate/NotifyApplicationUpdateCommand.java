package com.usac.jobseeker.ats.application.usecase.notifyapplicationupdate;

import com.usac.jobseeker.ats.domain.model.ApplicationId;
import java.util.Objects;
import java.util.UUID;

/**
 * Avisar al candidato de que cambió una de sus postulaciones (BR-TRACK-02, ADR-0022 sub-paso 4).
 *
 * @param eventId el evento de la bandeja, con el que se avisa una sola vez
 */
public record NotifyApplicationUpdateCommand(UUID eventId, ApplicationId applicationId) {

  public NotifyApplicationUpdateCommand {
    Objects.requireNonNull(eventId, "eventId");
    Objects.requireNonNull(applicationId, "applicationId");
  }
}
