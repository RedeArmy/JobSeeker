package com.usac.jobseeker.cv.application.usecase.renderbrandedcv;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/**
 * Genera el CV de marca de un candidato con una plantilla del reclutador. **Quien llama garantiza
 * que el reclutador puede ver a ese candidato** (es postulante de una vacante que gestiona,
 * BR-CVGEN-04): `cv` solo comprueba la plantilla.
 *
 * @param includeContact si el CV lleva correo y teléfono; por omisión, no
 */
public record RenderBrandedCvCommand(
    AccountId recruiter, UUID templateId, AccountId candidate, boolean includeContact) {

  public RenderBrandedCvCommand {
    Objects.requireNonNull(recruiter, "recruiter");
    Objects.requireNonNull(templateId, "templateId");
    Objects.requireNonNull(candidate, "candidate");
  }
}
