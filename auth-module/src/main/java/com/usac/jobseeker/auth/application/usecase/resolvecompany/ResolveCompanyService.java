package com.usac.jobseeker.auth.application.usecase.resolvecompany;

import com.usac.jobseeker.auth.application.support.CompanyAliasStorePort;
import com.usac.jobseeker.auth.domain.model.CompanyNameKey;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class ResolveCompanyService implements ResolveCompanyUseCase {

  private final CompanyAliasStorePort aliases;

  public ResolveCompanyService(CompanyAliasStorePort aliases) {
    this.aliases = Objects.requireNonNull(aliases, "aliases");
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<UUID> execute(String name) {
    try {
      return aliases.companyOf(CompanyNameKey.of(name));
    } catch (ValidationFailedException _) {
      // Un nombre sin contenido no es un error del empleo declarado: simplemente no enlaza.
      return Optional.empty();
    }
  }
}
