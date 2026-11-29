package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import com.usac.jobseeker.job.application.usecase.listjobpostings.JobPostingPage;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.domain.model.RecruitingStage;
import com.usac.jobseeker.job.domain.model.WorkModality;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

/**
 * Una página de vacantes con los metadatos de la convención (api-contract-overview §5). Cada fila
 * es un resumen sin descripción ni requisitos, que se piden al abrir la vacante; los campos de
 * gestión van solo en el listado propio (BR-VIS-03).
 */
@Schema(name = "JobPostingPage", description = "Una página de vacantes.")
public record JobPostingPageResponse(
    List<Item> content,
    @Schema(example = "0") int page,
    @Schema(example = "20") int size,
    @Schema(example = "134") long totalElements) {

  @Schema(name = "JobPostingSummary", description = "Una vacante resumida.")
  public record Item(
      String id,
      @Schema(
              description =
                  "`PUBLISHED` o `CLOSED` en el listado general; cualquiera salvo"
                      + " `DELETED` en el propio.")
          JobStatus status,
      String title,
      WorkModality modality,
      @Schema(example = "GT") String country,
      JobPostingResponse.Salary salary,
      boolean acceptingApplications,
      @Schema(description = "Primera publicación, en UTC; vacía en un borrador.")
          String publishedAt,
      @Schema(description = "Solo en el listado propio: etapa de reclutamiento.")
          RecruitingStage recruitingStage,
      @Schema(description = "Solo en el listado propio: última edición.") String updatedAt) {

    static Item from(JobPosting p, boolean owner) {
      return new Item(
          p.id().toString(),
          p.status(),
          p.details().title(),
          p.details().modality(),
          p.details().country(),
          JobPostingResponse.Salary.from(p.details().salary()),
          p.acceptingApplications(),
          iso(p.publishedAt()),
          owner ? p.recruitingStage() : null,
          owner ? iso(p.updatedAt()) : null);
    }

    private static String iso(Instant instant) {
      return instant == null ? null : instant.toString();
    }
  }

  static JobPostingPageResponse from(JobPostingPage page) {
    return new JobPostingPageResponse(
        page.content().stream().map(p -> Item.from(p, page.ownedByViewer())).toList(),
        page.page(),
        page.size(),
        page.totalElements());
  }
}
