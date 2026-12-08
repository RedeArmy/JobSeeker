package com.usac.jobseeker.job.infrastructure.adapter.out.auth;

import com.usac.jobseeker.auth.application.usecase.notifyaccount.NotifyAccountUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.CandidateNoticePort;
import org.springframework.stereotype.Component;

/** Los avisos al candidato por el caso de uso público de `auth` (ARCH-04, ADR-0022). */
@Component
public class AuthCandidateNotices implements CandidateNoticePort {

  private final NotifyAccountUseCase notices;

  public AuthCandidateNotices(NotifyAccountUseCase notices) {
    this.notices = notices;
  }

  @Override
  public void notify(AccountId candidate, String noticeType) {
    notices.execute(candidate, noticeType);
  }
}
