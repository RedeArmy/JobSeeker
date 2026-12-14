package com.usac.jobseeker.job.application.usecase.getcompanypostings;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Las vacantes publicadas para la empresa o por sus miembros. */
public interface CompanyPostingsPort {

  /**
   * @param companyId nulo para un independiente, que solo tiene las suyas
   */
  List<CompanyPosting> of(UUID companyId, Collection<AccountId> owners);
}
