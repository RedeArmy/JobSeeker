package com.usac.jobseeker.auth.application.usecase.resolveabusereport;

import com.usac.jobseeker.auth.domain.model.ReportStatus;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/**
 * La decisión de un operador: `DISMISSED` o `ACTIONED`. Nunca vuelve a `OPEN`.
 *
 * @param note opcional, hasta 500 caracteres; solo la ve el operador
 */
public record ResolveAbuseReportCommand(
    AccountId operator, UUID reportId, ReportStatus decision, String note) {

  public ResolveAbuseReportCommand {
    Objects.requireNonNull(operator, "operator");
    Objects.requireNonNull(reportId, "reportId");
    Objects.requireNonNull(decision, "decision");
  }
}
