package com.usac.jobseeker.matching.infrastructure.adapter.out.job;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.getapplicationgate.ApplicationGate;
import com.usac.jobseeker.job.application.usecase.getapplicationgate.GetApplicationGateQuery;
import com.usac.jobseeker.job.application.usecase.getapplicationgate.GetApplicationGateUseCase;
import com.usac.jobseeker.matching.application.usecase.explainscore.HiddenPostingPort;
import com.usac.jobseeker.matching.domain.model.JobPostingId;
import org.springframework.stereotype.Component;

/**
 * Para quien `job` le oculta una vacante, la puerta de postulación responde que no existe
 * (ADR-0035): se reutiliza esa respuesta en vez de repetir las reglas aquí.
 */
@Component
public class JobHiddenPostings implements HiddenPostingPort {

  private final GetApplicationGateUseCase gate;

  public JobHiddenPostings(GetApplicationGateUseCase gate) {
    this.gate = gate;
  }

  @Override
  public boolean isHidden(AccountId candidate, JobPostingId job) {
    return gate.execute(new GetApplicationGateQuery(candidate, job.value()))
        == ApplicationGate.NOT_FOUND;
  }
}
