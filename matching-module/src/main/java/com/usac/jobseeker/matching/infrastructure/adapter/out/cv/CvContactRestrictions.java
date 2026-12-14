package com.usac.jobseeker.matching.infrastructure.adapter.out.cv;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.getcontactrestrictions.GetContactRestrictionsUseCase;
import com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob.ContactRestrictionPort;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Las restricciones que impone el candidato, por el caso de uso público de `cv` (ARCH-04). */
@Component
public class CvContactRestrictions implements ContactRestrictionPort {

  private final GetContactRestrictionsUseCase restrictions;

  public CvContactRestrictions(GetContactRestrictionsUseCase restrictions) {
    this.restrictions = restrictions;
  }

  @Override
  public Set<AccountId> restrictedFor(AccountId recruiter) {
    return restrictions.execute(recruiter);
  }
}
