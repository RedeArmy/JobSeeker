package com.usac.jobseeker.matching.application.usecase.rankjobsbyquery;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.matching.application.usecase.embedentity.EmbeddingClientPort;
import com.usac.jobseeker.matching.application.usecase.embedentity.EmbeddingRejectedException;
import com.usac.jobseeker.matching.application.usecase.embedentity.EmbeddingUnavailableException;
import com.usac.jobseeker.matching.domain.model.EmbeddableText;
import com.usac.jobseeker.matching.domain.model.EmbeddingVector;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). El texto pasa por la
 * redacción de datos personales antes de llegar al modelo (ADR-0017) y no aparece en logs ni
 * métricas (BR-DATA-01).
 */
public class RankJobsByQueryService implements RankJobsByQueryUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(RankJobsByQueryService.class);
  private static final String USE_CASE = "rank_jobs_by_query";

  private final EmbeddingClientPort model;
  private final NearestJobsPort jobs;
  private final QuerySearchPolicy policy;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;
  private final Semaphore slots;
  private final AtomicReference<Instant> resumeAt = new AtomicReference<>(Instant.MIN);
  private final Map<EmbeddableText, EmbeddingVector> recent;

  /**
   * @param model con un límite de tiempo corto: no es el del cálculo de los vectores guardados
   */
  public RankJobsByQueryService(
      EmbeddingClientPort model,
      NearestJobsPort jobs,
      QuerySearchPolicy policy,
      UseCaseMetricsPort metrics,
      Clock clock) {
    this.model = Objects.requireNonNull(model, "model");
    this.jobs = Objects.requireNonNull(jobs, "jobs");
    this.policy = Objects.requireNonNull(policy, "policy");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.slots = new Semaphore(policy.maxConcurrent());
    this.recent = new RecentVectors(policy.cacheSize());
  }

  @Override
  public RankJobsByQueryResult execute(RankJobsByQueryQuery query) {
    Optional<EmbeddingVector> vector =
        vectorOf(EmbeddableText.of(policy.instruction() + query.text()));
    if (vector.isEmpty()) {
      return RankJobsByQueryResult.unavailable();
    }
    var found =
        jobs.nearestPublished(
            vector.get(), model.model(), policy.neighbours(), policy.minSimilarity());
    metrics.count(USE_CASE, "ok");
    return new RankJobsByQueryResult(true, found);
  }

  private Optional<EmbeddingVector> vectorOf(EmbeddableText text) {
    synchronized (recent) {
      EmbeddingVector known = recent.get(text);
      if (known != null) {
        return Optional.of(known);
      }
    }
    if (clock.instant().isBefore(resumeAt.get())) {
      return skipped("cooling_down");
    }
    if (!slots.tryAcquire()) {
      return skipped("busy");
    }
    try {
      EmbeddingVector vector = model.embed(text).vector();
      synchronized (recent) {
        recent.put(text, vector);
      }
      return Optional.of(vector);
    } catch (EmbeddingUnavailableException unavailable) {
      resumeAt.set(clock.instant().plus(policy.cooldown()));
      LOG.warn(
          "event=query_embedding_unavailable La búsqueda sigue solo por texto durante {} s",
          policy.cooldown().toSeconds(),
          unavailable);
      return skipped("unavailable");
    } catch (EmbeddingRejectedException rejected) {
      LOG.warn("event=query_embedding_rejected El modelo rechazó una consulta", rejected);
      return skipped("rejected");
    } finally {
      slots.release();
    }
  }

  private Optional<EmbeddingVector> skipped(String outcome) {
    metrics.count(USE_CASE, outcome);
    return Optional.empty();
  }

  /** Los últimos vectores pedidos; al llenarse sale el menos usado. */
  private static final class RecentVectors extends LinkedHashMap<EmbeddableText, EmbeddingVector> {

    private static final long serialVersionUID = 1L;

    private final int capacity;

    private RecentVectors(int capacity) {
      super(16, 0.75f, true);
      this.capacity = capacity;
    }

    @Override
    protected boolean removeEldestEntry(Map.Entry<EmbeddableText, EmbeddingVector> eldest) {
      return size() > capacity;
    }

    @Override
    public boolean equals(Object other) {
      return other == this;
    }

    @Override
    public int hashCode() {
      return System.identityHashCode(this);
    }
  }
}
