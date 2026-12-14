package com.usac.jobseeker.auth.application.usecase.getcompanyname;

import java.util.Optional;
import java.util.UUID;

/** El nombre con que se registró una empresa; vacío si no existe. */
public interface GetCompanyNameUseCase {

  Optional<String> execute(UUID companyId);
}
