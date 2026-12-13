package com.usac.jobseeker.auth.application.usecase.normalizecompanyname;

import com.usac.jobseeker.auth.domain.model.CompanyNameKey;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.util.Optional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class NormalizeCompanyNameService implements NormalizeCompanyNameUseCase {

  @Override
  public Optional<String> execute(String name) {
    try {
      return Optional.of(CompanyNameKey.of(name));
    } catch (ValidationFailedException _) {
      return Optional.empty();
    }
  }
}
