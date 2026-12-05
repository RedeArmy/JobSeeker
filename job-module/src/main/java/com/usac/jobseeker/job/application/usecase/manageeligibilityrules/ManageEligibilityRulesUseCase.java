package com.usac.jobseeker.job.application.usecase.manageeligibilityrules;

import com.usac.jobseeker.job.application.support.EligibilityRulesView;

/** Puerto de entrada: reemplaza las reglas de elegibilidad de una vacante propia. */
public interface ManageEligibilityRulesUseCase {

  EligibilityRulesView execute(ManageEligibilityRulesCommand command);
}
