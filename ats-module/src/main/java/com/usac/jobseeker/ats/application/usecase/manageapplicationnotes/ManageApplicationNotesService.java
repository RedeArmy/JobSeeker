package com.usac.jobseeker.ats.application.usecase.manageapplicationnotes;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.ApplicationNotesStorePort;
import com.usac.jobseeker.ats.application.support.ApplicationStorePort;
import com.usac.jobseeker.ats.application.support.OwnedJobPort;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.ApplicationNote;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). REQ-R-02: notas internas
 * del reclutador sobre una postulación de una vacante que gestiona; el candidato nunca las ve. Una
 * postulación ajena, o la propia (BR-ACCT-05), no existe para quien llama (`404`, BR-VIS-03). Solo
 * el autor edita o quita su nota: una ajena tampoco existe para él. La auditoría (REQ-P-04) guarda
 * quién escribió, nunca el texto.
 */
public class ManageApplicationNotesService implements ManageApplicationNotesUseCase {

  private static final String USE_CASE = "manage_application_notes";
  private static final String NOT_FOUND = "not_found";

  private final ActorCapabilityPort capabilities;
  private final OwnedJobPort jobs;
  private final ApplicationStorePort applications;
  private final ApplicationNotesStorePort notes;
  private final Records records;
  private final Supplier<UUID> ids;
  private final Clock clock;

  /** La métrica y la auditoría. */
  public record Records(UseCaseMetricsPort metrics, AuditPort audit) {}

  public ManageApplicationNotesService(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      ApplicationStorePort applications,
      ApplicationNotesStorePort notes,
      Records records,
      Supplier<UUID> ids,
      Clock clock) {
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.jobs = Objects.requireNonNull(jobs, "jobs");
    this.applications = Objects.requireNonNull(applications, "applications");
    this.notes = Objects.requireNonNull(notes, "notes");
    this.records = Objects.requireNonNull(records, "records");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public List<ApplicationNote> execute(ManageApplicationNotesCommand command) {
    AccountId recruiter = command.recruiter();
    Application application = requireManaged(recruiter, command.applicationId());
    Instant now = clock.instant();
    String action =
        switch (command) {
          case ManageApplicationNotesCommand.Add add -> {
            String body = ApplicationNote.cleanBody(add.body());
            notes.insert(
                new ApplicationNote(
                    ids.get(), application.id().value(), recruiter, body, now, now, false));
            yield "NOTE_ADDED";
          }
          case ManageApplicationNotesCommand.Edit edit -> {
            String body = ApplicationNote.cleanBody(edit.body());
            if (!notes.update(edit.noteId(), recruiter, body, now)) {
              throw failed(NOT_FOUND, new NotFoundException());
            }
            yield "NOTE_EDITED";
          }
          case ManageApplicationNotesCommand.Remove remove -> {
            if (!notes.delete(remove.noteId(), recruiter)) {
              throw failed(NOT_FOUND, new NotFoundException());
            }
            yield "NOTE_REMOVED";
          }
        };
    records
        .audit()
        .append(
            new AuditEntry(recruiter, action, "APPLICATION", application.id().value(), Map.of()));
    records
        .metrics()
        .count(USE_CASE, command.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT));
    return notes.findByApplication(application.id().value());
  }

  // 403 sin la capacidad; 404 si no es de una vacante que gestiona o es su propia postulación.
  private Application requireManaged(AccountId recruiter, UUID applicationId) {
    if (!capabilities.isRecruiter(recruiter)) {
      throw failed("forbidden", new ForbiddenCapabilityException());
    }
    return applications
        .findById(new ApplicationId(applicationId))
        .filter(a -> !a.candidateAccountId().equals(recruiter))
        .filter(a -> jobs.jobStatus(recruiter, a.jobPostingId()).isPresent())
        .orElseThrow(() -> failed(NOT_FOUND, new NotFoundException()));
  }

  private <E extends RuntimeException> E failed(String outcome, E error) {
    records.metrics().count(USE_CASE, outcome);
    return error;
  }
}
