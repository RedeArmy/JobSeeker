package com.usac.jobseeker.ats.infrastructure.adapter.out.job;

import com.usac.jobseeker.ats.application.usecase.getcompanyprocesses.ColleaguePostingsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.getcolleaguepostings.GetColleaguePostingsUseCase;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Las vacantes de los colegas, por el caso de uso público de `job` (ARCH-04). */
@Component
public class JobColleaguePostings implements ColleaguePostingsPort {

  private final GetColleaguePostingsUseCase postings;

  public JobColleaguePostings(GetColleaguePostingsUseCase postings) {
    this.postings = postings;
  }

  @Override
  public List<UUID> of(AccountId recruiter) {
    return postings.execute(recruiter);
  }
}
