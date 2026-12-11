package com.usac.jobseeker.auth.application.usecase.reportabuse;

import java.util.UUID;

public interface ReportAbuseUseCase {

  /** El identificador de la denuncia; repetir una abierta sobre lo mismo no crea otra. */
  Result execute(ReportAbuseCommand command);

  /**
   * @param created falso si ya había una abierta de esa persona sobre ese objetivo
   */
  record Result(UUID id, boolean created) {}
}
