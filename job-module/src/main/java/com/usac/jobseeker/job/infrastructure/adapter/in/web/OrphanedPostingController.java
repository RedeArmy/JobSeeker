package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.caller;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.postingId;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.required;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.assignorphanedposting.AssignOrphanedPostingCommand;
import com.usac.jobseeker.job.application.usecase.assignorphanedposting.AssignOrphanedPostingUseCase;
import com.usac.jobseeker.job.application.usecase.listorphanedpostings.ListOrphanedPostingsUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** El canal del operador sobre las vacantes de empresa sin gestor (BR-JOB-27, ADR-0029). */
@RestController
@Tag(name = "job")
public class OrphanedPostingController {

  private static final String BASE = "/api/v1/admin/orphaned-postings";

  private final ListOrphanedPostingsUseCase list;
  private final AssignOrphanedPostingUseCase assign;

  public OrphanedPostingController(
      ListOrphanedPostingsUseCase list, AssignOrphanedPostingUseCase assign) {
    this.list = list;
    this.assign = assign;
  }

  @GetMapping(BASE)
  @Operation(
      summary = "Vacantes de empresa sin gestor",
      description =
          "Su reclutador dejó la empresa o su cuenta se anonimizó y no había respaldo. Para quien"
              + " no es operador responde `404`.",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = ApiDocs.OK, description = "Las vacantes sin gestor.")
  @JobWriteResponses
  public List<ListOrphanedPostingsUseCase.Orphan> orphanedPostings(Principal principal) {
    return list.execute(caller(principal));
  }

  @PostMapping(BASE + "/{id}/assignment")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Asignar una vacante sin gestor",
      description = "A un miembro activo de la misma empresa; pasa con sus postulaciones.",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @ApiResponse(responseCode = "204", description = "Asignada.")
  @JobWriteResponses
  public void assignPosting(
      Principal principal, @PathVariable String id, @RequestBody Assignee body) {
    assign.execute(
        new AssignOrphanedPostingCommand(
            caller(principal),
            postingId(id).value(),
            new AccountId(required("accountId", body.accountId()))));
  }

  /** El reclutador que la recibe. */
  @Schema(name = "Assignee")
  public record Assignee(UUID accountId) {}
}
