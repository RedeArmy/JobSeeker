package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import com.usac.jobseeker.tracker.application.usecase.listmyapplications.MyApplicationsPage;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Una página de postulaciones con los metadatos de la convención (api-contract-overview §8). */
@Schema(name = "MyApplicationPage", description = "Una página de las postulaciones del candidato.")
public record MyApplicationPageResponse(
    List<MyApplicationResponse> content,
    @Schema(example = "0") int page,
    @Schema(example = "20") int size,
    @Schema(description = "Todas las postulaciones del candidato.", example = "134")
        long totalElements) {

  static MyApplicationPageResponse from(MyApplicationsPage page) {
    return new MyApplicationPageResponse(
        page.items().stream().map(MyApplicationResponse::from).toList(),
        page.page(),
        page.size(),
        page.totalElements());
  }
}
