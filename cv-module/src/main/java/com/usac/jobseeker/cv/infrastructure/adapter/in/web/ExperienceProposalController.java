package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.rules.IdentifierRules;
import com.usac.jobseeker.cv.application.usecase.decideexperienceproposal.ConfirmExperienceCommand;
import com.usac.jobseeker.cv.application.usecase.decideexperienceproposal.DecideExperienceProposalUseCase;
import com.usac.jobseeker.cv.domain.model.EmploymentTerm;
import com.usac.jobseeker.cv.domain.model.PositionDetails;
import com.usac.jobseeker.cv.domain.model.PositionRelationship;
import com.usac.jobseeker.cv.domain.model.PositionSchedule;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** La experiencia propuesta al contratar, por la API (ADR-0035 D13). */
@RestController
@Tag(name = "cv", description = "Perfil profesional y de candidato (módulo cv).")
public class ExperienceProposalController {

  private static final String PATH = "/api/v1/me/experience-proposals";

  private final DecideExperienceProposalUseCase proposals;

  public ExperienceProposalController(DecideExperienceProposalUseCase proposals) {
    this.proposals = proposals;
  }

  public record Proposal(
      UUID id, String title, String company, String description, LocalDate startDate) {}

  /** Un puesto activo sobre el que se pregunta si sigue. */
  public record ActivePosition(UUID id, String company, String title, LocalDate startDate) {}

  public record Proposals(List<Proposal> proposals, List<ActivePosition> activePositions) {}

  /** La experiencia confirmada; `ended` dice cuáles puestos activos terminaron y cuándo. */
  public record Confirmation(
      String company,
      String title,
      LocalDate startDate,
      LocalDate endDate,
      String description,
      String clientCompany,
      EmploymentTerm term,
      PositionSchedule schedule,
      PositionRelationship relationship,
      Map<UUID, LocalDate> ended) {}

  @GetMapping(PATH)
  @Operation(
      summary = "Experiencias propuestas al contratarme",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @CandidateWriteResponses
  public Proposals pending(Principal principal) {
    var view = proposals.pending(caller(principal));
    return new Proposals(
        view.proposals().stream()
            .map(p -> new Proposal(p.id(), p.title(), p.company(), p.description(), p.startDate()))
            .toList(),
        view.active().stream()
            .map(e -> new ActivePosition(e.id().value(), e.company(), e.title(), e.startDate()))
            .toList());
  }

  @PostMapping(PATH + "/{id}/confirmation")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Confirmar la experiencia propuesta",
      description =
          "La añade al perfil, editada o no. No cierra ningún puesto que no venga en `ended`.",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @CandidateWriteResponses
  public void confirm(
      Principal principal, @PathVariable String id, @RequestBody Confirmation body) {
    proposals.confirm(
        new ConfirmExperienceCommand(
            caller(principal),
            IdentifierRules.uuidOrNotFound(id),
            body.company(),
            body.title(),
            body.startDate(),
            body.endDate(),
            body.description(),
            body.clientCompany(),
            body.term(),
            new PositionDetails(body.schedule(), body.relationship()),
            body.ended() == null ? Map.of() : body.ended()));
  }

  @DeleteMapping(PATH + "/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Descartar la experiencia propuesta",
      security = @SecurityRequirement(name = ApiDocs.BEARER))
  @CandidateWriteResponses
  public void dismiss(Principal principal, @PathVariable String id) {
    proposals.dismiss(caller(principal), IdentifierRules.uuidOrNotFound(id));
  }

  private static AccountId caller(Principal principal) {
    return AccountId.fromSubject(principal.getName());
  }
}
