package com.usac.jobseeker.auth.application.usecase.resolvecompany;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * La empresa registrada que corresponde a un nombre escrito a mano (ADR-0035 D4): igualdad exacta
 * tras normalizar contra el nombre y los alias aprobados, nunca parcial. Lo usa `cv` para enlazar
 * un empleo declarado; no devuelve nada de la empresa más que su identificador.
 */
public interface ResolveCompanyUseCase {

  /** Vacío si el nombre no vale o no coincide con ninguna empresa. */
  Optional<UUID> execute(String name);

  /** Las empresas registradas que coinciden con alguno de los nombres, en una sola lectura. */
  default Set<UUID> executeAll(Collection<String> names) {
    return names.stream()
        .flatMap(name -> execute(name).stream())
        .collect(java.util.stream.Collectors.toSet());
  }
}
