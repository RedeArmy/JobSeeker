package com.usac.jobseeker.cv.application.usecase.getmyrecruiterprofile;

import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.RecruiterCapabilityPort;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.RecruiterProfileStorePort;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.RecruiterProfileView;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class GetMyRecruiterProfileService implements GetMyRecruiterProfileUseCase {

  private final RecruiterProfileStorePort profiles;
  private final RecruiterCapabilityPort capabilities;

  public GetMyRecruiterProfileService(
      RecruiterProfileStorePort profiles, RecruiterCapabilityPort capabilities) {
    this.profiles = Objects.requireNonNull(profiles, "profiles");
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
  }

  @Override
  @Transactional(readOnly = true)
  public RecruiterProfileView execute(AccountId account) {
    if (!capabilities.isRecruiter(account)) {
      throw new ForbiddenCapabilityException();
    }
    return profiles
        .findByAccount(account)
        .map(p -> RecruiterProfileView.of(p.details(), p.version()))
        .orElse(RecruiterProfileView.NOT_CREATED);
  }
}
