package com.usac.jobseeker.ats.infrastructure.adapter.out.auth;

import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.RecruiterKindPort;
import com.usac.jobseeker.auth.application.usecase.getrecruiterbadge.GetRecruiterBadgeUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterBadge;
import org.springframework.stereotype.Component;

/** Si quien contacta es independiente, por la insignia que publica `auth` (ARCH-04). */
@Component
public class AuthRecruiterKind implements RecruiterKindPort {

  private final GetRecruiterBadgeUseCase badges;

  public AuthRecruiterKind(GetRecruiterBadgeUseCase badges) {
    this.badges = badges;
  }

  @Override
  public boolean isIndependent(AccountId recruiter) {
    return badges.of(recruiter) == RecruiterBadge.INDEPENDENT;
  }
}
