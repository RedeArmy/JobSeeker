package com.usac.jobseeker.ats.infrastructure.adapter.out.job;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.ats.application.support.CompanyPostingsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.getcompanypostings.CompanyPosting;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CompanyPostingAdaptersTest {

  private final AccountId recruiter = new AccountId(UUID.randomUUID());
  private final UUID posting = UUID.randomUUID();

  @Test
  void theyTranslateWhatJobPublishes() {
    var company =
        new JobCompanyPostings(of -> List.of(new CompanyPosting(posting, "Backend", recruiter)));
    var colleagues = new JobColleaguePostings(of -> List.of(posting));

    assertThat(company.of(recruiter))
        .containsExactly(new CompanyPostingsPort.Posting(posting, "Backend", recruiter));
    assertThat(colleagues.of(recruiter)).containsExactly(posting);
  }
}
