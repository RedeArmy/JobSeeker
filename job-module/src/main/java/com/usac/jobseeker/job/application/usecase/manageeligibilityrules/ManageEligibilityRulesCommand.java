package com.usac.jobseeker.job.application.usecase.manageeligibilityrules;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.domain.model.EligibilityRuleDraft;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Reemplazar el conjunto de reglas de elegibilidad de una vacante propia. Crear, modificar, activar
 * y desactivar es enviar el conjunto que debe quedar, como con los requisitos: se valida como un
 * todo (BR-ELIG-05).
 */
public record ManageEligibilityRulesCommand(
    AccountId owner, JobPostingId id, long expectedVersion, List<EligibilityRuleDraft> rules) {

  public ManageEligibilityRulesCommand {
    Objects.requireNonNull(owner, "owner");
    Objects.requireNonNull(id, "id");
    // Admite nulos dentro de la lista: la validación del conjunto dice qué posición falta (400).
    rules = rules == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(rules));
    JobChange.requireValidVersion(expectedVersion);
  }
}
