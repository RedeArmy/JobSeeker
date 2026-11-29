package com.usac.jobseeker.job.application.usecase.listjobpostings;

/** Puerto de entrada: el listado propio del reclutador o el general del candidato. */
public interface ListJobPostingsUseCase {

  JobPostingPage execute(ListJobPostingsQuery query);
}
