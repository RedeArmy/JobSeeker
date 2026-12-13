package com.usac.jobseeker.cv.application.usecase.gethiddenrecruiting;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/** Lo que `auth` sabe de las empresas registradas. */
public interface CompanyRegistryPort {

  Set<UUID> companiesNamed(Collection<String> names);

  Set<AccountId> membersOf(Collection<UUID> companies);
}
