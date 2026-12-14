package com.usac.jobseeker.cv.application.usecase.getcontactrestrictions;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** La empresa del reclutador, que conoce `auth`. */
public interface RecruiterCompanyPort {

  record Company(UUID id, Set<String> nameKeys) {}

  Optional<Company> companyOf(AccountId recruiter);
}
