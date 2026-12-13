package com.usac.jobseeker.cv.infrastructure.adapter.out.auth;

import com.usac.jobseeker.auth.application.usecase.resolvecompany.ResolveCompanyUseCase;
import com.usac.jobseeker.cv.application.usecase.manageexperiences.EmployerDirectoryPort;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Pregunta a `auth` por la empresa registrada que corresponde a un nombre usando su caso de uso
 * público: `cv` nunca lee `companies` ni `company_aliases` (ARCH-04). La igualdad exacta tras
 * normalizar es de `auth`; aquí no se reimplementa.
 *
 * <p>Se registra a sí mismo como componente porque es el único lugar donde `cv` puede nombrar un
 * tipo de `auth` (ver `AuthCandidateCapability`).
 */
@Component
public class AuthEmployerDirectory implements EmployerDirectoryPort {

  private final ResolveCompanyUseCase resolve;

  public AuthEmployerDirectory(ResolveCompanyUseCase resolve) {
    this.resolve = resolve;
  }

  @Override
  public Optional<UUID> companyOf(String name) {
    return resolve.execute(name);
  }
}
