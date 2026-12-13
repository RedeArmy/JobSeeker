package com.usac.jobseeker.job.application.usecase.runsavedjobsearchalerts;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.job.application.support.CandidateFactsPort;
import com.usac.jobseeker.job.application.support.CandidateNoticePort;
import com.usac.jobseeker.job.application.support.CapabilityPort;
import com.usac.jobseeker.job.application.support.HiddenPostingsPort;
import com.usac.jobseeker.job.application.support.JobPostingStorePort;
import com.usac.jobseeker.job.application.support.SavedJobSearchStorePort;
import com.usac.jobseeker.job.application.usecase.searchjobpostings.JobSearchStorePort;
import com.usac.jobseeker.job.application.usecase.searchjobpostings.SearchJobPostingsQuery;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.SavedJobSearch;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). REQ-C-02: por cada búsqueda
 * que ya toca (su frecuencia es el tope de avisos), la ejecuta **como la persona** (misma
 * visibilidad que el listado, BR-JOB-11 y BR-ELIG-04) y avisa **una sola vez** si hay vacantes
 * publicadas después de la última revisión. Sin resultados no avisa. La búsqueda es solo por texto,
 * sin consultar el modelo: una alerta no debe costar una llamada de IA por cada revisión.
 *
 * <p>La última revisión avanza siempre, también sin vacantes nuevas: así un aviso nunca cuenta dos
 * veces la misma vacante. Cada pasada acota su trabajo con una tanda. El texto buscado no se
 * registra (BR-DATA-01).
 */
public class RunSavedJobSearchAlertsService implements RunSavedJobSearchAlertsUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(RunSavedJobSearchAlertsService.class);
  private static final String USE_CASE = "run_saved_job_search_alerts";
  static final String NOTICE_TYPE = "SAVED_SEARCH_DIGEST";
  private static final int PAGE = 50;

  private final SavedJobSearchStorePort searches;
  private final JobSearchStorePort search;
  private final JobPostingStorePort postings;
  private final Effects effects;
  private final Clock clock;
  private final int batchSize;

  /** Lo que se consulta de la cuenta y el aviso que sale. */
  public record Effects(
      CapabilityPort capabilities,
      FeatureFlagsPort flags,
      CandidateFactsPort facts,
      HiddenPostingsPort hidden,
      CandidateNoticePort notices,
      UseCaseMetricsPort metrics) {}

  public RunSavedJobSearchAlertsService(
      SavedJobSearchStorePort searches,
      JobSearchStorePort search,
      JobPostingStorePort postings,
      Effects effects,
      Clock clock,
      int batchSize) {
    this.searches = Objects.requireNonNull(searches, "searches");
    this.search = Objects.requireNonNull(search, "search");
    this.postings = Objects.requireNonNull(postings, "postings");
    this.effects = Objects.requireNonNull(effects, "effects");
    this.clock = Objects.requireNonNull(clock, "clock");
    if (batchSize <= 0) {
      throw new IllegalArgumentException("batchSize debe ser positivo");
    }
    this.batchSize = batchSize;
  }

  @Override
  @Transactional
  public Result execute() {
    Instant now = clock.instant();
    int checked = 0;
    int notified = 0;
    int skipped = 0;
    for (SavedJobSearch saved : searches.findDue(now, batchSize)) {
      if (!effects.capabilities().isCandidate(saved.account())
          || !effects.flags().isEnabledFor(FeatureFlags.SAVED_SEARCH_ALERTS, saved.account())) {
        skipped++;
        continue;
      }
      checked++;
      if (hasNewPostings(saved)) {
        effects.notices().notify(saved.account(), NOTICE_TYPE);
        notified++;
      }
      searches.markChecked(saved.id(), now);
    }
    effects.metrics().count(USE_CASE, notified > 0 ? "notified" : "nothing");
    if (checked > 0) {
      LOG.info(
          "event=saved_search_alerts checked={} notified={} Alertas de búsquedas revisadas",
          checked,
          notified);
    }
    return new Result(checked, notified, skipped);
  }

  // Ejecutada como quien guardó la búsqueda: lo que no ve en el listado tampoco lo avisa.
  private boolean hasNewPostings(SavedJobSearch saved) {
    var criteria =
        new SearchJobPostingsQuery(
            saved.account(),
            saved.text(),
            saved.modality(),
            saved.country(),
            null,
            null,
            null,
            saved.onlyOpen(),
            0,
            PAGE);
    var hits =
        search.search(
            criteria,
            List.of(),
            effects.facts().of(saved.account()),
            effects.hidden().of(saved.account()));
    List<JobPosting> found = postings.findAllByIds(hits.ids());
    return found.stream()
        .map(JobPosting::publishedAt)
        .anyMatch(published -> published != null && published.isAfter(saved.lastCheckedAt()));
  }
}
