package com.usac.jobseeker.ats.application.support;

import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.UUID;

/**
 * Lo que `matching` guarda de una postulación (TD-040, ADR-0017 F6): al postular, la copia del
 * perfil que el candidato presentó y la foto del puntaje; al cambiar de etapa, otra foto del
 * puntaje, para tener su historial por etapa. Se llama dentro de la transacción del cambio: si
 * falla, el cambio tampoco queda (regla 3 del TDD).
 */
public interface ApplicationSnapshotPort {

  void snapshotOnSubmit(AccountId candidate, UUID jobPostingId, ApplicationId application);

  void snapshotOnStageChange(AccountId candidate, UUID jobPostingId, ApplicationId application);
}
