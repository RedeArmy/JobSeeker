package com.usac.jobseeker.ats.application.usecase.listapplicationnotes;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.ApplicationNotesStorePort;
import com.usac.jobseeker.ats.application.support.ApplicationStorePort;
import com.usac.jobseeker.ats.application.support.OwnedJobPort;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.ApplicationNote;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Leer las notas de un
 * candidato queda registrado (REQ-P-04), sin el texto; por eso escribe y es transaccional.
 */
public class ListApplicationNotesService implements ListApplicationNotesUseCase {

  private final ActorCapabilityPort capabilities;
  private final OwnedJobPort jobs;
  private final ApplicationStorePort applications;
  private final ApplicationNotesStorePort notes;
  private final AuditPort audit;

  public ListApplicationNotesService(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      ApplicationStorePort applications,
      ApplicationNotesStorePort notes,
      AuditPort audit) {
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.jobs = Objects.requireNonNull(jobs, "jobs");
    this.applications = Objects.requireNonNull(applications, "applications");
    this.notes = Objects.requireNonNull(notes, "notes");
    this.audit = Objects.requireNonNull(audit, "audit");
  }

  @Override
  @Transactional
  public List<ApplicationNote> execute(ListApplicationNotesQuery query) {
    if (!capabilities.isRecruiter(query.recruiter())) {
      throw new ForbiddenCapabilityException();
    }
    applications
        .findById(new ApplicationId(query.applicationId()))
        .filter(a -> !a.candidateAccountId().equals(query.recruiter()))
        .filter(a -> jobs.jobStatus(query.recruiter(), a.jobPostingId()).isPresent())
        .orElseThrow(NotFoundException::new);
    audit.append(
        new AuditEntry(
            query.recruiter(), "NOTES_VIEWED", "APPLICATION", query.applicationId(), Map.of()));
    return notes.findByApplication(query.applicationId());
  }
}
