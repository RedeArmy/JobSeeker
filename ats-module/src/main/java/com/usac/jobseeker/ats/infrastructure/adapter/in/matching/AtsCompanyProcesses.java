package com.usac.jobseeker.ats.infrastructure.adapter.in.matching;

import com.usac.jobseeker.ats.application.usecase.getcompanyprocesses.GetCompanyProcessesUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob.CompanyProcessPort;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Implementa el puerto de `matching` sobre los procesos de `ats` (ADR-0035 §5). */
@Component
public class AtsCompanyProcesses implements CompanyProcessPort {

  private final GetCompanyProcessesUseCase processes;

  public AtsCompanyProcesses(GetCompanyProcessesUseCase processes) {
    this.processes = processes;
  }

  @Override
  public Set<AccountId> inProcessWithColleagues(AccountId recruiter) {
    return processes.inProcessWithColleagues(recruiter);
  }

  @Override
  public Set<AccountId> alreadyApplied(AccountId recruiter, UUID jobPostingId) {
    return processes.alreadyApplied(recruiter, jobPostingId);
  }

  @Override
  public Set<AccountId> processedBefore(AccountId recruiter, Set<AccountId> candidates) {
    return processes.processedBefore(recruiter, candidates);
  }
}
