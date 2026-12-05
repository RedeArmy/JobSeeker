package com.usac.jobseeker.job.application.support;

import com.usac.jobseeker.job.domain.model.EligibilityRule;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import java.util.List;

/**
 * Puerto de salida de las reglas de elegibilidad: hijas del agregado, se leen y reemplazan con él.
 */
public interface EligibilityRulesStorePort {

  /** Las reglas, activas o no, en el orden en que el reclutador las escribió; vacía si no hay. */
  List<EligibilityRule> findByPosting(JobPostingId id);

  /** Reemplaza el conjunto completo; el llamador ya avanzó la versión de la vacante. */
  void replace(JobPostingId id, List<EligibilityRule> rules);
}
