package com.usac.jobseeker.auth.application.usecase.normalizecompanyname;

import java.util.Optional;

/** La clave con que se comparan los nombres de empresa, para que otro módulo pueda guardarla. */
public interface NormalizeCompanyNameUseCase {

  /** Vacío si el nombre no tiene contenido comparable. */
  Optional<String> execute(String name);
}
