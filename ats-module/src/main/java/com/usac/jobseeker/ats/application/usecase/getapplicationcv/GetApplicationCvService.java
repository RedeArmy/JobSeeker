package com.usac.jobseeker.ats.application.usecase.getapplicationcv;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.ApplicationCvPort;
import com.usac.jobseeker.ats.application.support.ApplicationStorePort;
import com.usac.jobseeker.ats.application.support.OwnedJobPort;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.GoneException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import java.net.URI;
import java.util.Map;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Se autoriza por la vacante
 * de la postulación **antes** de pedir la firma: un CV nunca se firma para quien no es el dueño
 * (regla 1, ADR-0021 §3).
 */
public class GetApplicationCvService implements GetApplicationCvUseCase {

  private static final String USE_CASE = "get_application_cv";

  private final ActorCapabilityPort capabilities;
  private final OwnedJobPort jobs;
  private final ApplicationStorePort store;
  private final ApplicationCvPort cvs;
  private final UseCaseMetricsPort metrics;
  private final AuditPort audit;

  public GetApplicationCvService(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      ApplicationStorePort store,
      ApplicationCvPort cvs,
      UseCaseMetricsPort metrics,
      AuditPort audit) {
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.jobs = Objects.requireNonNull(jobs, "jobs");
    this.store = Objects.requireNonNull(store, "store");
    this.cvs = Objects.requireNonNull(cvs, "cvs");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.audit = Objects.requireNonNull(audit, "audit");
  }

  @Override
  // Escribe: entregar el CV de un candidato queda registrado (REQ-P-04).
  @Transactional
  public URI execute(GetApplicationCvQuery query) {
    if (!capabilities.isRecruiter(query.recruiter())) {
      throw failed("forbidden", new ForbiddenCapabilityException());
    }
    Application application =
        store
            .findById(new ApplicationId(query.applicationId()))
            // BR-ACCT-05: nunca la propia, aunque ahora le haya tocado la vacante como respaldo.
            .filter(a -> !a.candidateAccountId().equals(query.recruiter()))
            .filter(a -> jobs.jobStatus(query.recruiter(), a.jobPostingId()).isPresent())
            .orElseThrow(() -> failed("not_found", new NotFoundException()));
    return switch (cvs.presign(application.candidateProfileId(), application.cvFileId())) {
      case ApplicationCvPort.Signed(URI url) -> {
        audit.append(
            new AuditEntry(
                query.recruiter(),
                "APPLICANT_CV_ACCESSED",
                "APPLICATION",
                query.applicationId(),
                Map.of()));
        metrics.count(USE_CASE, "issued");
        yield url;
      }
      case ApplicationCvPort.Gone() -> throw failed("gone", new GoneException());
      case ApplicationCvPort.Missing() -> throw failed("not_found", new NotFoundException());
    };
  }

  private <E extends RuntimeException> E failed(String outcome, E error) {
    metrics.count(USE_CASE, outcome);
    return error;
  }
}
