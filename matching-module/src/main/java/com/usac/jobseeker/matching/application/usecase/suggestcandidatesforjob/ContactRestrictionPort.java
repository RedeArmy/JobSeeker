package com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Set;

/** A quién no puede ver un reclutador por lo que el candidato declaró o decidió (lo sabe `cv`). */
public interface ContactRestrictionPort {

  Set<AccountId> restrictedFor(AccountId recruiter);
}
