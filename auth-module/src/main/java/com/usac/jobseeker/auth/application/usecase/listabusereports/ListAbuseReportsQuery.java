package com.usac.jobseeker.auth.application.usecase.listabusereports;

import com.usac.jobseeker.auth.domain.model.ReportStatus;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;

/** Las denuncias de un estado, paginadas. Solo para operadores. */
public record ListAbuseReportsQuery(AccountId operator, ReportStatus status, int page, int size) {

  public static final int MAX_SIZE = 100;
  public static final int MAX_PAGE = 10_000;

  public ListAbuseReportsQuery {
    Objects.requireNonNull(operator, "operator");
    status = status == null ? ReportStatus.OPEN : status;
  }
}
