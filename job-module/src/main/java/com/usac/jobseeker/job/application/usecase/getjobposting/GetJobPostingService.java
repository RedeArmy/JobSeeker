package com.usac.jobseeker.job.application.usecase.getjobposting;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.job.application.support.CapabilityPort;
import com.usac.jobseeker.job.application.support.JobPostingStorePort;
import com.usac.jobseeker.job.application.support.JobPostingView;
import com.usac.jobseeker.job.application.support.JobRequirementsStorePort;
import com.usac.jobseeker.job.application.support.PostingAccess;
import com.usac.jobseeker.job.application.support.PostingVisibility;
import com.usac.jobseeker.job.application.usecase.validatejobeligibility.ValidateJobEligibilityQuery;
import com.usac.jobseeker.job.application.usecase.validatejobeligibility.ValidateJobEligibilityUseCase;
import com.usac.jobseeker.job.domain.model.JobPosting;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). El dueño ve su vacante en
 * cualquier estado salvo eliminada. Cualquier otra cuenta necesita la capacidad de candidato y solo
 * ve las visibles (BR-JOB-11): un borrador o una archivada ajena **no existe** para ella, y no se
 * confirma que exista (404, no 403); tampoco se distingue a quien no es candidato. Todo se lee en
 * una transacción de solo lectura.
 */
public class GetJobPostingService implements GetJobPostingUseCase {

  private static final String USE_CASE = "get_job_posting";

  private final JobPostingStorePort postings;
  private final JobRequirementsStorePort requirements;
  private final CapabilityPort capabilities;
  private final UseCaseMetricsPort metrics;
  private final PostingAccess access;
  private final ValidateJobEligibilityUseCase eligibility;
  private final PostingVisibility visibility;

  public GetJobPostingService(
      JobPostingStorePort postings,
      JobRequirementsStorePort requirements,
      CapabilityPort capabilities,
      UseCaseMetricsPort metrics,
      PostingAccess access,
      ValidateJobEligibilityUseCase eligibility,
      PostingVisibility visibility) {
    this.postings = Objects.requireNonNull(postings, "postings");
    this.requirements = Objects.requireNonNull(requirements, "requirements");
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.access = Objects.requireNonNull(access, "access");
    this.eligibility = Objects.requireNonNull(eligibility, "eligibility");
    this.visibility = Objects.requireNonNull(visibility, "visibility");
  }

  @Override
  @Transactional(readOnly = true)
  public JobPostingView execute(GetJobPostingQuery query) {
    JobPosting posting =
        postings
            .findById(query.id())
            .orElseThrow(() -> failed("not_found", new NotFoundException()));
    // Quien dejó la empresa la ve, como mucho, como cualquier candidato (BR-JOB-26).
    boolean owner = access.manages(query.viewer(), posting);
    // Quien no es el dueño ni candidato recibe lo mismo que ante un identificador inexistente: un
    // 403 aquí confirmaría que la vacante existe (TDD de job §5, regla 2).
    if (!owner
        && (!capabilities.isCandidate(query.viewer())
            || !posting.status().isVisibleToCandidates())) {
      throw failed("not_found", new NotFoundException());
    }
    // ADR-0035: la de quien está excluido o de su propio empleador tampoco existe para él.
    if (!owner && visibility.isHidden(posting.id(), query.viewer())) {
      throw failed("hidden", new NotFoundException());
    }
    // BR-VIS-07: una vacante que una regla le oculta tampoco existe para él, como en el listado.
    if (!owner
        && eligibility
            .execute(new ValidateJobEligibilityQuery(query.viewer(), posting.id().value()))
            .hidden()) {
      throw failed("hidden", new NotFoundException());
    }
    metrics.count(USE_CASE, owner ? "owner" : "candidate");
    return new JobPostingView(posting, requirements.findByPosting(posting.id()), owner);
  }

  private <E extends RuntimeException> E failed(String outcome, E error) {
    metrics.count(USE_CASE, outcome);
    return error;
  }
}
