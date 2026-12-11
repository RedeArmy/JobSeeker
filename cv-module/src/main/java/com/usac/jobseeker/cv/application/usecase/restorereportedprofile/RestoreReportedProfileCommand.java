package com.usac.jobseeker.cv.application.usecase.restorereportedprofile;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/**
 * Un operador devuelve a los sugeridos un perfil que había retirado. El operador sale del token.
 */
public record RestoreReportedProfileCommand(AccountId operator, UUID candidateProfileId) {

  public RestoreReportedProfileCommand {
    Objects.requireNonNull(operator, "operator");
    Objects.requireNonNull(candidateProfileId, "candidateProfileId");
  }
}
