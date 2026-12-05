package com.usac.jobseeker.job.application.support;

import com.usac.jobseeker.job.domain.model.EligibilityRule;
import com.usac.jobseeker.job.domain.model.JobPosting;
import java.util.List;
import java.util.Objects;

/**
 * Las reglas de elegibilidad de una vacante con la vacante que las tiene, para su dueño: la versión
 * de la vacante es la que hay que enviar al cambiarlas. Un candidato nunca las ve como conjunto,
 * solo las que incumple (BR-ELIG-03).
 */
public record EligibilityRulesView(JobPosting posting, List<EligibilityRule> rules) {

  public EligibilityRulesView {
    Objects.requireNonNull(posting, "posting");
    rules = List.copyOf(rules);
  }
}
