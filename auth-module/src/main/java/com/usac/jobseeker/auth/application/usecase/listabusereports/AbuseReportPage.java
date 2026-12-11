package com.usac.jobseeker.auth.application.usecase.listabusereports;

import com.usac.jobseeker.auth.domain.model.AbuseReport;
import java.util.List;

/** Una página de denuncias; `hasNext` evita contar toda la tabla. */
public record AbuseReportPage(List<AbuseReport> reports, boolean hasNext) {

  public AbuseReportPage {
    reports = List.copyOf(reports);
  }
}
