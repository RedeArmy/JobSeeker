package com.usac.jobseeker.cv.application.usecase.hidereportedprofile;

import java.util.UUID;

/** Un operador actuó sobre la denuncia de un perfil: lo retira de los sugeridos (BR-MOD-03). */
public interface HideReportedProfileUseCase {

  /** `true` si lo retiró ahora; `false` si no existe o ya estaba retirado (idempotente). */
  boolean execute(UUID candidateProfileId);
}
