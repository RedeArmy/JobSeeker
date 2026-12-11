package com.usac.jobseeker.cv.application.usecase.saverecruiterprofile;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Objects;

/** Guarda la empresa y la especialización; `expectedVersion` es 0 si aún no existe. */
public record SaveRecruiterProfileCommand(
    AccountId accountId, String company, List<String> specializations, long expectedVersion) {

  public SaveRecruiterProfileCommand {
    Objects.requireNonNull(accountId, "accountId");
  }
}
