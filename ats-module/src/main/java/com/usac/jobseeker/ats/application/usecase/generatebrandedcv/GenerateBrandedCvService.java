package com.usac.jobseeker.ats.application.usecase.generatebrandedcv;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.ApplicationStorePort;
import com.usac.jobseeker.ats.application.support.BrandedCvPort;
import com.usac.jobseeker.ats.application.support.OwnedJobPort;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import java.util.Map;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Se autoriza por la vacante
 * de la postulación **antes** de pedir el PDF, con la misma regla que el CV con que postuló: nunca
 * a quien no gestiona esa vacante ni a uno mismo (BR-ACCT-05). La exportación queda en la auditoría
 * con la plantilla y si llevó contacto, nunca el contenido (BR-CVGEN-04, REQ-P-04).
 */
public class GenerateBrandedCvService implements GenerateBrandedCvUseCase {

  private static final String USE_CASE = "generate_branded_cv";

  private final ActorCapabilityPort capabilities;
  private final OwnedJobPort jobs;
  private final ApplicationStorePort store;
  private final BrandedCvPort cvs;
  private final UseCaseMetricsPort metrics;
  private final AuditPort audit;

  public GenerateBrandedCvService(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      ApplicationStorePort store,
      BrandedCvPort cvs,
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
  // Escribe: `cv` registra la exportación y aquí queda la auditoría, en la misma transacción.
  @Transactional
  public BrandedCvPort.Rendered execute(GenerateBrandedCvQuery query) {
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
    BrandedCvPort.Rendered cv;
    try {
      cv =
          cvs.render(
              query.recruiter(),
              query.templateId(),
              application.candidateAccountId(),
              query.includeContact());
    } catch (NotFoundException missing) {
      metrics.count(USE_CASE, "template_not_found");
      throw missing;
    }
    audit.append(
        new AuditEntry(
            query.recruiter(),
            "BRANDED_CV_EXPORTED",
            "APPLICATION",
            query.applicationId(),
            Map.of(
                "template", query.templateId().toString(),
                "contact", Boolean.toString(query.includeContact()))));
    metrics.count(USE_CASE, query.includeContact() ? "with_contact" : "without_contact");
    return cv;
  }

  private <E extends RuntimeException> E failed(String outcome, E error) {
    metrics.count(USE_CASE, outcome);
    return error;
  }
}
