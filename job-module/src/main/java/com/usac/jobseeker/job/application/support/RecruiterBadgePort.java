package com.usac.jobseeker.job.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterBadge;

/**
 * Puerto de salida: la insignia que se muestra de un reclutador (D43). La calcula `auth` a partir
 * de la verificación y de su causa; `job` solo la pregunta.
 */
public interface RecruiterBadgePort {

  /** `NONE` si no está verificado, está suspendido o no es reclutador. */
  RecruiterBadge badgeOf(AccountId account);
}
