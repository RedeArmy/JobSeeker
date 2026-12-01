package com.usac.jobseeker.job.application.usecase.searchjobpostings;

import com.usac.jobseeker.job.application.usecase.listjobpostings.JobPostingPage;
import java.util.Objects;

/**
 * Una página de resultados.
 *
 * @param semantic falso si se respondió solo por texto: no había texto o el vector de la consulta
 *     no estaba disponible (ADR-0023)
 */
public record SearchJobPostingsResult(JobPostingPage page, boolean semantic) {
  public SearchJobPostingsResult {
    Objects.requireNonNull(page, "page");
  }
}
