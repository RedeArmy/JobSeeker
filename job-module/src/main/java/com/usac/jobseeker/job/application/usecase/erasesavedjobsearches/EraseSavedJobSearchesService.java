package com.usac.jobseeker.job.application.usecase.erasesavedjobsearches;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.SavedJobSearchStorePort;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Lo que una persona buscó
 * dice qué le interesa: al anonimizarla se borra. Idempotente.
 */
public class EraseSavedJobSearchesService implements EraseSavedJobSearchesUseCase {

  private static final String USE_CASE = "erase_saved_job_searches";

  private final SavedJobSearchStorePort searches;
  private final UseCaseMetricsPort metrics;

  public EraseSavedJobSearchesService(
      SavedJobSearchStorePort searches, UseCaseMetricsPort metrics) {
    this.searches = Objects.requireNonNull(searches, "searches");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional
  public void execute(AccountId account) {
    metrics.count(USE_CASE, searches.eraseOf(account) > 0 ? "erased" : "nothing");
  }
}
