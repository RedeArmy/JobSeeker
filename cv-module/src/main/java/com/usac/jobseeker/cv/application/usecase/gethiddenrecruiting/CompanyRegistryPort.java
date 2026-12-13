package com.usac.jobseeker.cv.application.usecase.gethiddenrecruiting;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Lo que `auth` sabe de las empresas registradas. */
public interface CompanyRegistryPort {

  Set<UUID> companiesNamed(Collection<String> names);

  /** La clave con que se compara ese nombre; vacío si no tiene contenido. */
  Optional<String> keyOf(String name);

  Set<AccountId> membersOf(Collection<UUID> companies);
}
