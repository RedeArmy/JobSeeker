package com.usac.jobseeker.job.application.usecase.managesavedjobsearches;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.job.application.support.CapabilityPort;
import com.usac.jobseeker.job.application.support.SavedJobSearchStorePort;
import com.usac.jobseeker.job.domain.model.SavedJobSearch;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). REQ-C-02: una persona con
 * la capacidad de candidato guarda hasta {@value SavedJobSearch#MAX_PER_ACCOUNT} búsquedas de
 * vacantes para recibir un aviso con las nuevas. Detrás de la bandera `saved-search-alerts`:
 * apagada, no existe (`404`). El texto buscado no se registra en ninguna métrica ni log
 * (BR-DATA-01).
 */
public class ManageSavedJobSearchesService implements ManageSavedJobSearchesUseCase {

  private static final String USE_CASE = "manage_saved_job_searches";

  private final CapabilityPort capabilities;
  private final SavedJobSearchStorePort searches;
  private final FeatureFlagsPort flags;
  private final UseCaseMetricsPort metrics;
  private final Supplier<UUID> ids;
  private final Clock clock;

  public ManageSavedJobSearchesService(
      CapabilityPort capabilities,
      SavedJobSearchStorePort searches,
      FeatureFlagsPort flags,
      UseCaseMetricsPort metrics,
      Supplier<UUID> ids,
      Clock clock) {
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.searches = Objects.requireNonNull(searches, "searches");
    this.flags = Objects.requireNonNull(flags, "flags");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public List<SavedJobSearch> execute(ManageSavedJobSearchesCommand command) {
    if (!capabilities.isCandidate(command.account())) {
      throw failed("forbidden", new ForbiddenCapabilityException());
    }
    if (!flags.isEnabledFor(FeatureFlags.SAVED_SEARCH_ALERTS, command.account())) {
      throw failed("disabled", new NotFoundException());
    }
    switch (command) {
      case ManageSavedJobSearchesCommand.Add add -> add(add);
      case ManageSavedJobSearchesCommand.Remove(var account, var searchId)
          when !searches.delete(searchId, account) ->
          throw failed("not_found", new NotFoundException());
      case ManageSavedJobSearchesCommand.Remove _ -> {
        // Se quitó: no queda nada más que hacer.
      }
    }
    metrics.count(USE_CASE, command.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT));
    return searches.findByAccount(command.account());
  }

  private void add(ManageSavedJobSearchesCommand.Add add) {
    SavedJobSearch search =
        SavedJobSearch.create(
            ids.get(),
            add.account(),
            add.text(),
            add.modality(),
            add.country(),
            add.frequency(),
            clock.instant());
    if (!searches.insertIfUnderLimit(search, SavedJobSearch.MAX_PER_ACCOUNT)) {
      throw failed(
          "limit",
          new ValidationFailedException(List.of(new FieldViolation("searches", "TOO_MANY"))));
    }
  }

  private <E extends RuntimeException> E failed(String outcome, E error) {
    metrics.count(USE_CASE, outcome);
    return error;
  }
}
