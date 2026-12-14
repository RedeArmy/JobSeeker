package com.usac.jobseeker.job.application.usecase.getcolleaguepostings;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.UUID;

/**
 * Las vacantes de la empresa de un reclutador que llevan **otros** (ADR-0035 D11): las publicadas
 * para la empresa y las personales de sus miembros. Sin empresa, ninguna (D61).
 */
public interface GetColleaguePostingsUseCase {

  List<UUID> execute(AccountId recruiter);
}
