package com.usac.jobseeker.cv.application.usecase.getcurrentemployers;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Puerto de salida: lee los enlaces de las experiencias activas de varias cuentas a la vez. */
public interface CurrentEmployersPort {

  /** Las empresas (propias y cliente) de los puestos activos en `today`, por cuenta. */
  Map<AccountId, Set<UUID>> activeOn(LocalDate today, Collection<AccountId> accounts);
}
