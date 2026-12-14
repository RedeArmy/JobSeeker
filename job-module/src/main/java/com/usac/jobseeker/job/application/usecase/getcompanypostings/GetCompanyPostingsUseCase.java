package com.usac.jobseeker.job.application.usecase.getcompanypostings;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;

/**
 * Las vacantes de la empresa de un reclutador, también las suyas (ADR-0035 D12): donde la empresa
 * pudo haber procesado a alguien. Un independiente es su propia empresa (D61).
 */
public interface GetCompanyPostingsUseCase {

  List<CompanyPosting> execute(AccountId recruiter);
}
