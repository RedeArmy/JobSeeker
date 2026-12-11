package com.usac.jobseeker.cv.application.usecase.restorereportedprofile;

public interface RestoreReportedProfileUseCase {

  /**
   * `true` si lo devolvió ahora; `false` si no estaba retirado o no existe. Para quien no es
   * operador el canal no existe (`404`).
   */
  boolean execute(RestoreReportedProfileCommand command);
}
