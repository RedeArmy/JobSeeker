package com.usac.jobseeker.job.application.usecase.listjobpostings;

import com.usac.jobseeker.job.domain.model.JobPosting;
import java.util.List;

/**
 * Una página del listado. `ownedByViewer` decide, como en {@code JobPostingView}, qué campos de
 * gestión se exponen: en `OPEN` nunca, y nunca quién escribió la vacante (BR-VIS-03).
 */
public record JobPostingPage(
    List<JobPosting> content, int page, int size, long totalElements, boolean ownedByViewer) {

  public JobPostingPage {
    content = List.copyOf(content);
  }
}
