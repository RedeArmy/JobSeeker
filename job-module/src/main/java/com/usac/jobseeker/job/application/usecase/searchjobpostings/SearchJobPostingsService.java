package com.usac.jobseeker.job.application.usecase.searchjobpostings;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.rules.FormatRules;
import com.usac.jobseeker.common.domain.rules.SalaryRules;
import com.usac.jobseeker.job.application.support.CandidateFactsPort;
import com.usac.jobseeker.job.application.support.CapabilityPort;
import com.usac.jobseeker.job.application.support.HiddenPostingsPort;
import com.usac.jobseeker.job.application.support.JobPostingStorePort;
import com.usac.jobseeker.job.application.usecase.listjobpostings.JobPostingPage;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). **Sin transacción propia**:
 * el vector de la consulta es una llamada HTTP y no puede tener una conexión tomada mientras
 * espera. El texto buscado no se registra en ningún log ni métrica (BR-DATA-01).
 */
public class SearchJobPostingsService implements SearchJobPostingsUseCase {

  private static final String USE_CASE = "search_job_postings";

  private final JobSearchStorePort search;
  private final JobPostingStorePort postings;
  private final CapabilityPort capabilities;
  private final JobSemanticRankingPort semantic;
  private final UseCaseMetricsPort metrics;
  private final CandidateFactsPort facts;
  private final HiddenPostingsPort hidden;

  public SearchJobPostingsService(
      JobSearchStorePort search,
      JobPostingStorePort postings,
      CapabilityPort capabilities,
      JobSemanticRankingPort semantic,
      UseCaseMetricsPort metrics,
      CandidateFactsPort facts,
      HiddenPostingsPort hidden) {
    this.search = Objects.requireNonNull(search, "search");
    this.postings = Objects.requireNonNull(postings, "postings");
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.semantic = Objects.requireNonNull(semantic, "semantic");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.facts = Objects.requireNonNull(facts, "facts");
    this.hidden = Objects.requireNonNull(hidden, "hidden");
  }

  @Override
  public SearchJobPostingsResult execute(SearchJobPostingsQuery query) {
    // Es el mismo universo que el listado general: exige la capacidad de candidato (BR-ACCT-04).
    if (!capabilities.isCandidate(query.viewer())) {
      metrics.count(USE_CASE, "forbidden");
      throw new ForbiddenCapabilityException();
    }
    SearchJobPostingsQuery clean = validated(query);
    Optional<List<UUID>> neighbours =
        clean.text() == null ? Optional.empty() : semantic.nearest(clean.text());
    JobSearchStorePort.Hits hits =
        search.search(
            clean,
            neighbours.orElse(List.of()),
            facts.of(clean.viewer()),
            hidden.of(clean.viewer()));
    metrics.count(USE_CASE, neighbours.isPresent() ? "hybrid" : "text_only");
    return new SearchJobPostingsResult(
        new JobPostingPage(inOrder(hits.ids()), clean.page(), clean.size(), hits.total(), false),
        neighbours.isPresent());
  }

  // La lectura por lote no garantiza orden: manda el de la búsqueda. Una que desapareció entre las
  // dos lecturas se omite.
  private List<JobPosting> inOrder(List<JobPostingId> ids) {
    Map<JobPostingId, JobPosting> found =
        postings.findAllByIds(ids).stream()
            .collect(Collectors.toMap(JobPosting::id, Function.identity()));
    return ids.stream().map(found::get).filter(Objects::nonNull).toList();
  }

  private static SearchJobPostingsQuery validated(SearchJobPostingsQuery q) {
    List<FieldViolation> violations = new ArrayList<>();
    if (q.page() < 0 || q.page() > SearchJobPostingsQuery.MAX_PAGE) {
      violations.add(new FieldViolation("page", FormatRules.OUT_OF_RANGE));
    }
    if (q.size() < 1 || q.size() > SearchJobPostingsQuery.MAX_SIZE) {
      violations.add(new FieldViolation("size", FormatRules.OUT_OF_RANGE));
    }
    String text =
        FormatRules.singleLine("q", q.text(), SearchJobPostingsQuery.MAX_TEXT, false, violations);
    String country = FormatRules.country("country", q.country(), false, violations);
    // Moneda y periodo solo cuentan si se filtra por un importe.
    String currency = null;
    if (q.salaryMin() != null) {
      currency =
          SalaryRules.check(
                  q.salaryMin(), null, q.salaryCurrency(), q.salaryPeriod() != null, violations)
              .currency();
    }
    if (!violations.isEmpty()) {
      throw new ValidationFailedException(violations);
    }
    return new SearchJobPostingsQuery(
        q.viewer(),
        text,
        q.modality(),
        country,
        q.salaryMin(),
        currency,
        q.salaryMin() == null ? null : q.salaryPeriod(),
        q.onlyOpen(),
        q.page(),
        q.size());
  }
}
