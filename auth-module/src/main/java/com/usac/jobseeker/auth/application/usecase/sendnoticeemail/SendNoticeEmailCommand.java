package com.usac.jobseeker.auth.application.usecase.sendnoticeemail;

import java.util.Objects;
import java.util.UUID;

/** Entregar por correo el aviso `noticeId`, creado dentro de la aplicación (ADR-0022). */
public record SendNoticeEmailCommand(UUID noticeId) {

  public SendNoticeEmailCommand {
    Objects.requireNonNull(noticeId, "noticeId");
  }
}
