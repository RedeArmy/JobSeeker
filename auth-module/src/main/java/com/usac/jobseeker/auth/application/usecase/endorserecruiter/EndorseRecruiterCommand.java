package com.usac.jobseeker.auth.application.usecase.endorserecruiter;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

/** Un colega verificado avala a otro de su misma empresa, o retira su aval (D22). */
public record EndorseRecruiterCommand(AccountId endorser, AccountId endorsed, boolean revoke) {

  public EndorseRecruiterCommand {
    Objects.requireNonNull(endorser, "endorser");
    Objects.requireNonNull(endorsed, "endorsed");
  }
}
