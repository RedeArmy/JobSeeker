package com.usac.jobseeker.job.infrastructure.adapter.out.cv;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.gethiddenrecruiting.GetHiddenRecruitingUseCase;
import com.usac.jobseeker.job.application.support.HiddenPostings;
import com.usac.jobseeker.job.application.support.HiddenPostingsPort;
import org.springframework.stereotype.Component;

/** Lo que el descubrimiento oculta, por el caso de uso público de `cv` (ARCH-04). */
@Component
public class CvHiddenPostings implements HiddenPostingsPort {

  private final GetHiddenRecruitingUseCase hidden;

  public CvHiddenPostings(GetHiddenRecruitingUseCase hidden) {
    this.hidden = hidden;
  }

  @Override
  public HiddenPostings of(AccountId candidate) {
    var view = hidden.execute(candidate);
    return new HiddenPostings(view.companies(), view.recruiters());
  }
}
