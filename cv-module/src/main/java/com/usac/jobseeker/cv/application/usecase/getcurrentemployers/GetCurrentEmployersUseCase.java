package com.usac.jobseeker.cv.application.usecase.getcurrentemployers;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Las empresas registradas donde cada cuenta tiene un puesto activo hoy, propio o de su empresa
 * cliente (ADR-0035 D3, D19, D51). «Activo» se evalúa al consultar (D52): un puesto temporal que
 * vence se levanta solo. Devuelve solo identificadores de empresa: ni el texto del empleo ni el
 * cargo salen de `cv` por aquí.
 */
public interface GetCurrentEmployersUseCase {

  /** Cuentas sin empleador registrado activo no aparecen en el mapa. */
  Map<AccountId, Set<UUID>> execute(Collection<AccountId> accounts);
}
