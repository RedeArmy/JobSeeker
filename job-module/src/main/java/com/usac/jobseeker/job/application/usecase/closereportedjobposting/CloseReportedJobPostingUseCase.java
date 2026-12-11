package com.usac.jobseeker.job.application.usecase.closereportedjobposting;

import com.usac.jobseeker.job.domain.model.JobPostingId;

/** Cierra una vacante publicada que un operador retiró tras una denuncia (REQ-P-05). */
public interface CloseReportedJobPostingUseCase {

  /** `true` si la cerró; `false` si ya no estaba publicada o no existe (idempotente). */
  boolean execute(JobPostingId posting);
}
