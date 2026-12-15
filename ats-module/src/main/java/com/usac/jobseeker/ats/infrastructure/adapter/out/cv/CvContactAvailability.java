package com.usac.jobseeker.ats.infrastructure.adapter.out.cv;

import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.ContactAvailabilityPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.getvisibleavailability.GetVisibleAvailabilityQuery;
import com.usac.jobseeker.cv.application.usecase.getvisibleavailability.GetVisibleAvailabilityUseCase;
import org.springframework.stereotype.Component;

/** La disponibilidad que `cv` deja ver a ese reclutador: la regla no se reimplementa aquí. */
@Component
public class CvContactAvailability implements ContactAvailabilityPort {

  private final GetVisibleAvailabilityUseCase availability;

  public CvContactAvailability(GetVisibleAvailabilityUseCase availability) {
    this.availability = availability;
  }

  @Override
  public boolean isUnavailable(AccountId candidate, AccountId recruiter) {
    return "UNAVAILABLE"
        .equals(availability.execute(new GetVisibleAvailabilityQuery(candidate, recruiter)));
  }
}
