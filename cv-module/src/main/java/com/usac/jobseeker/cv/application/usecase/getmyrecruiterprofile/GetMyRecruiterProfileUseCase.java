package com.usac.jobseeker.cv.application.usecase.getmyrecruiterprofile;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.RecruiterProfileView;

/** Lee lo que el perfil de reclutador añade, para que su dueño lo edite. */
public interface GetMyRecruiterProfileUseCase {

  /**
   * @throws com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException sin la capacidad
   */
  RecruiterProfileView execute(AccountId account);
}
