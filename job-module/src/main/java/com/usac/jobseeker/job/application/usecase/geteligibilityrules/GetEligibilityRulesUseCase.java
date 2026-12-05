package com.usac.jobseeker.job.application.usecase.geteligibilityrules;

import com.usac.jobseeker.job.application.support.EligibilityRulesView;

/** Puerto de entrada: las reglas de elegibilidad de una vacante propia, para editarlas. */
public interface GetEligibilityRulesUseCase {

  EligibilityRulesView execute(GetEligibilityRulesQuery query);
}
