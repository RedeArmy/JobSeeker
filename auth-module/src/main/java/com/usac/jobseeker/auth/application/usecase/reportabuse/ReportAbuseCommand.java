package com.usac.jobseeker.auth.application.usecase.reportabuse;

import com.usac.jobseeker.auth.domain.model.ReportReason;
import com.usac.jobseeker.auth.domain.model.ReportTarget;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/** Denunciar una vacante o un perfil. La cuenta sale del token. */
public record ReportAbuseCommand(
    AccountId reporter, ReportTarget kind, UUID targetId, ReportReason reason, String note) {

  public ReportAbuseCommand {
    Objects.requireNonNull(reporter, "reporter");
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(targetId, "targetId");
    Objects.requireNonNull(reason, "reason");
  }
}
