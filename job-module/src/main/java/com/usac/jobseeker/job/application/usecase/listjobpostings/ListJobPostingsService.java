package com.usac.jobseeker.job.application.usecase.listjobpostings;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.job.application.support.CandidateFactsPort;
import com.usac.jobseeker.job.application.support.CapabilityPort;
import com.usac.jobseeker.job.application.support.HiddenPostings;
import com.usac.jobseeker.job.application.support.HiddenPostingsPort;
import com.usac.jobseeker.job.application.support.JobPostingStorePort;
import com.usac.jobseeker.job.application.support.SuccessionPort;
import com.usac.jobseeker.job.domain.model.CandidateFacts;
import com.usac.jobseeker.job.domain.model.JobPosting;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Cada listado exige su
 * capacidad (BR-ACCT-04: cada una se comporta como si fuera la única de la cuenta) y se filtra en
 * SQL, no en memoria (TDD de job §5, regla 4). El listado general excluye las vacantes propias de
 * quien lo pide: no puede postular a ellas (BR-ACCT-05) y ya las ve en el suyo.
 *
 * <p>La página y el total se leen en la misma transacción de solo lectura; aun así pueden diferir
 * si otra transacción publica en medio, lo que en un listado es aceptable.
 */
public class ListJobPostingsService implements ListJobPostingsUseCase {

  private static final String USE_CASE = "list_job_postings";

  private final JobPostingStorePort postings;
  private final CapabilityPort capabilities;
  private final UseCaseMetricsPort metrics;
  private final SuccessionPort succession;
  private final CandidateFactsPort facts;
  private final HiddenPostingsPort hidden;

  public ListJobPostingsService(
      JobPostingStorePort postings,
      CapabilityPort capabilities,
      UseCaseMetricsPort metrics,
      SuccessionPort succession,
      CandidateFactsPort facts,
      HiddenPostingsPort hidden) {
    this.postings = Objects.requireNonNull(postings, "postings");
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.succession = Objects.requireNonNull(succession, "succession");
    this.facts = Objects.requireNonNull(facts, "facts");
    this.hidden = Objects.requireNonNull(hidden, "hidden");
  }

  @Override
  @Transactional(readOnly = true)
  public JobPostingPage execute(ListJobPostingsQuery query) {
    boolean mine = query.scope() == ListJobPostingsQuery.Scope.MINE;
    boolean allowed =
        mine ? capabilities.isRecruiter(query.viewer()) : capabilities.isCandidate(query.viewer());
    if (!allowed) {
      metrics.count(USE_CASE, "forbidden");
      throw new ForbiddenCapabilityException();
    }
    List<JobPosting> content;
    long total;
    if (mine) {
      // BR-JOB-26: las de una empresa que dejó desaparecen de su lista.
      var company = succession.plan(query.viewer()).companyId();
      content = postings.findOwned(query.viewer(), company, query.offset(), query.size());
      total = postings.countOwned(query.viewer(), company);
    } else {
      // BR-ELIG-04: las reglas que ocultan se evalúan en el mismo SQL, con los datos del perfil.
      CandidateFacts viewerFacts = facts.of(query.viewer());
      HiddenPostings from = hidden.of(query.viewer());
      content =
          postings.findVisibleToCandidates(
              query.viewer(), viewerFacts, from, query.offset(), query.size());
      total = postings.countVisibleToCandidates(query.viewer(), viewerFacts, from);
    }
    metrics.count(USE_CASE, mine ? "mine" : "open");
    return new JobPostingPage(content, query.page(), query.size(), total, mine);
  }
}
