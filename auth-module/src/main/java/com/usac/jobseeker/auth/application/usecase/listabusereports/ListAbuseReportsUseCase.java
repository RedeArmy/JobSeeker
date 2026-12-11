package com.usac.jobseeker.auth.application.usecase.listabusereports;

public interface ListAbuseReportsUseCase {

  AbuseReportPage execute(ListAbuseReportsQuery query);
}
