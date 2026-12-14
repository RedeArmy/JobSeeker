package com.usac.jobseeker.job.application.usecase.getcolleaguepostings;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** La empresa del reclutador (`auth`) y las vacantes de los demás en ella (`job`). */
public interface ColleaguePostingsPort {

  record Company(UUID id, Collection<AccountId> members) {}

  interface Companies {
    Optional<Company> of(AccountId recruiter);
  }

  List<UUID> postingsOfOthers(AccountId recruiter, Company company);
}
