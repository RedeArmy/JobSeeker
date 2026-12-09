package com.usac.jobseeker.matching.application.usecase.suggestprofilefields;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.matching.application.usecase.embedentity.EmbeddingClientPort;
import com.usac.jobseeker.matching.application.usecase.embedentity.EmbeddingRejectedException;
import com.usac.jobseeker.matching.application.usecase.embedentity.EmbeddingUnavailableException;
import com.usac.jobseeker.matching.domain.model.EmbeddableText;
import com.usac.jobseeker.matching.domain.model.EmbeddingVector;
import com.usac.jobseeker.matching.domain.service.VectorSimilarity;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compara el vector de la pregunta con los de las descripciones de cada campo (BR-APPQ-04). Los de
 * las descripciones se calculan la primera vez que se piden y se guardan en memoria por modelo: son
 * pocos, fijos y no se comparten entre instancias, así que no van a la base.
 */
public class SuggestProfileFieldsService implements SuggestProfileFieldsUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(SuggestProfileFieldsService.class);
  private static final String USE_CASE = "suggest_profile_fields";

  private final EmbeddingClientPort model;
  private final ProfileFieldDescriptions descriptions;
  private final QuestionLinkPolicy policy;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;
  private final Semaphore slots;
  private final AtomicReference<Instant> resumeAt = new AtomicReference<>(Instant.MIN);
  private final AtomicReference<Known> known = new AtomicReference<>();

  /** Los vectores de las descripciones y el modelo que los produjo. */
  private record Known(String model, Map<String, List<EmbeddingVector>> vectors) {}

  public SuggestProfileFieldsService(
      EmbeddingClientPort model,
      ProfileFieldDescriptions descriptions,
      QuestionLinkPolicy policy,
      UseCaseMetricsPort metrics,
      Clock clock) {
    this.model = Objects.requireNonNull(model, "model");
    this.descriptions = Objects.requireNonNull(descriptions, "descriptions");
    this.policy = Objects.requireNonNull(policy, "policy");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.slots = new Semaphore(policy.maxConcurrent());
  }

  @Override
  public SuggestProfileFieldsResult execute(SuggestProfileFieldsQuery query) {
    // Tras un fallo del modelo se espera antes de volver a llamarlo, como la búsqueda (ADR-0023):
    // cada intento fallido haría esperar al reclutador el límite de tiempo completo.
    if (clock.instant().isBefore(resumeAt.get())) {
      return skipped("cooling_down");
    }
    if (!slots.tryAcquire()) {
      return skipped("busy");
    }
    try {
      Map<String, List<EmbeddingVector>> fields = fieldVectors();
      EmbeddingVector asked =
          model.embed(EmbeddableText.of(policy.instruction() + query.text())).vector();
      List<SuggestProfileFieldsResult.Nearest> nearest =
          fields.entrySet().stream()
              .map(
                  e ->
                      new SuggestProfileFieldsResult.Nearest(
                          e.getKey(), closest(asked, e.getValue())))
              .filter(n -> n.similarity() >= policy.minSimilarity())
              .sorted(
                  Comparator.comparingDouble(SuggestProfileFieldsResult.Nearest::similarity)
                      .reversed())
              .limit(policy.maxSuggestions())
              .toList();
      metrics.count(USE_CASE, nearest.isEmpty() ? "none" : "ok");
      return new SuggestProfileFieldsResult(true, nearest);
    } catch (EmbeddingUnavailableException unavailable) {
      resumeAt.set(clock.instant().plus(policy.cooldown()));
      LOG.warn(
          "event=question_link_unavailable Sin sugerencia de vínculo durante {} s",
          policy.cooldown().toSeconds(),
          unavailable);
      return skipped("unavailable");
    } catch (EmbeddingRejectedException rejected) {
      LOG.warn("event=question_link_rejected El modelo rechazó un texto", rejected);
      return skipped("rejected");
    } finally {
      slots.release();
    }
  }

  // Un campo tiene varias descripciones (en español y en inglés): cuenta la más parecida.
  private static double closest(EmbeddingVector asked, List<EmbeddingVector> described) {
    return described.stream().mapToDouble(v -> VectorSimilarity.cosine(asked, v)).max().orElse(0);
  }

  private Map<String, List<EmbeddingVector>> fieldVectors() {
    String current = model.model();
    Known cached = known.get();
    if (cached != null && cached.model().equals(current)) {
      return cached.vectors();
    }
    Map<String, List<EmbeddingVector>> vectors = new LinkedHashMap<>();
    descriptions
        .byField()
        .forEach(
            (field, texts) -> {
              List<EmbeddingVector> embedded = new ArrayList<>();
              texts.forEach(t -> embedded.add(model.embed(EmbeddableText.of(t)).vector()));
              vectors.put(field, List.copyOf(embedded));
            });
    Map<String, List<EmbeddingVector>> ready = java.util.Collections.unmodifiableMap(vectors);
    known.set(new Known(current, ready));
    LOG.info("event=question_link_fields_embedded Descripciones de campos calculadas");
    return ready;
  }

  private SuggestProfileFieldsResult skipped(String outcome) {
    metrics.count(USE_CASE, outcome);
    return SuggestProfileFieldsResult.unavailable();
  }
}
