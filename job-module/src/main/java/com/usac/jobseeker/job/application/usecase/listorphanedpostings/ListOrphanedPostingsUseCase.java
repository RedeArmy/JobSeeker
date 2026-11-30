package com.usac.jobseeker.job.application.usecase.listorphanedpostings;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.UUID;

/** Puerto de entrada: las vacantes de empresa sin gestor, solo para un operador (BR-JOB-27). */
public interface ListOrphanedPostingsUseCase {

  List<Orphan> execute(AccountId operator);

  /** Una vacante sin gestor. */
  record Orphan(
      UUID jobPostingId, String title, String status, UUID companyId, UUID formerRecruiter) {}
}
