package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import com.usac.jobseeker.job.application.usecase.searchjobpostings.SearchJobPostingsResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Una página de resultados de búsqueda: las mismas filas del listado general. */
@Schema(name = "JobSearchPage", description = "Una página de resultados de la búsqueda.")
public record JobSearchResponse(
    List<JobPostingPageResponse.Item> content,
    @Schema(example = "0") int page,
    @Schema(example = "20") int size,
    @Schema(example = "3") long totalElements,
    @Schema(
            description =
                "Si el orden tuvo en cuenta el significado de lo buscado. Falso sin texto o si el"
                    + " modelo no respondió a tiempo: entonces es solo por texto (ADR-0023).")
        boolean semantic) {

  static JobSearchResponse from(SearchJobPostingsResult result) {
    var page = JobPostingPageResponse.from(result.page());
    return new JobSearchResponse(
        page.content(), page.page(), page.size(), page.totalElements(), result.semantic());
  }
}
