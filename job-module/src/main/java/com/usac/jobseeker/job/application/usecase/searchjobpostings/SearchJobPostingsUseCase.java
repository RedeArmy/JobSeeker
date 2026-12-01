package com.usac.jobseeker.job.application.usecase.searchjobpostings;

/** Buscar entre las vacantes que un candidato puede ver (ADR-0023, BR-JOB-11). */
public interface SearchJobPostingsUseCase {
  SearchJobPostingsResult execute(SearchJobPostingsQuery query);
}
