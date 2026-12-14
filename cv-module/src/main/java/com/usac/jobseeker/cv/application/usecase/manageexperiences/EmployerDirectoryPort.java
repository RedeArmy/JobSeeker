package com.usac.jobseeker.cv.application.usecase.manageexperiences;

import java.util.Optional;
import java.util.UUID;

/**
 * Puerto de salida: la empresa registrada que corresponde a un nombre escrito a mano (ADR-0035 D4).
 * Lo implementa un adaptador sobre `auth`, dueño de las empresas y de sus alias. Vacío si no
 * coincide con ninguna: una empresa no registrada es un empleo como cualquier otro.
 */
public interface EmployerDirectoryPort {

  /** Sin ninguna empresa registrada: lo que se usa mientras no haya un directorio real. */
  EmployerDirectoryPort NONE = name -> Optional.empty();

  Optional<UUID> companyOf(String name);
}
