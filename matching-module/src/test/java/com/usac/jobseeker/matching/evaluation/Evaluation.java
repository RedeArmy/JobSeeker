package com.usac.jobseeker.matching.evaluation;

import com.usac.jobseeker.matching.domain.model.Calibration;
import com.usac.jobseeker.matching.domain.model.CandidateSignals;
import com.usac.jobseeker.matching.domain.model.CompatibilityScore;
import com.usac.jobseeker.matching.domain.model.ExperienceAffinities;
import com.usac.jobseeker.matching.domain.model.JobSignals;
import com.usac.jobseeker.matching.domain.model.Weights;
import com.usac.jobseeker.matching.domain.service.CompatibilityAggregator;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.ToDoubleBiFunction;

/** Puntúa el conjunto dorado con el motor real y resume el orden por vacante. */
final class Evaluation {

  /** Una fila del conjunto: lo que el arnés de Python espera, más el coseno usado. */
  record Pair(String vacancy, String candidate, double cosine, int label, double score) {}

  record Summary(double ndcg10, double precision3, List<Pair> pairs) {}

  private Evaluation() {}

  static CompatibilityScore score(
      CandidateSignals candidate, JobSignals job, double cosine, LocalDate today) {
    return score(candidate, job, cosine, ExperienceAffinities.NONE, today);
  }

  static CompatibilityScore score(
      CandidateSignals candidate,
      JobSignals job,
      double cosine,
      ExperienceAffinities experiences,
      LocalDate today) {
    return CompatibilityAggregator.score(
        candidate,
        job,
        cosine,
        experiences,
        Weights.defaults(),
        Calibration.uncalibrated("evaluation"),
        today);
  }

  /**
   * @param cosine la similitud de cada par; con cero para todos, solo ordena la capa estructurada
   */
  static Summary run(GoldenSet golden, ToDoubleBiFunction<String, String> cosine) {
    return run(golden, cosine, (vacancy, candidate) -> ExperienceAffinities.NONE);
  }

  /**
   * @param experiences las afinidades de experiencia de cada par (TD-038); sin ellas, todas las
   *     experiencias cuentan enteras
   */
  static Summary run(
      GoldenSet golden,
      ToDoubleBiFunction<String, String> cosine,
      BiFunction<String, String, ExperienceAffinities> experiences) {
    List<Pair> pairs = new ArrayList<>();
    double ndcg = 0;
    double precision = 0;
    for (var vacancy : golden.vacancies().entrySet()) {
      List<Pair> ofVacancy = new ArrayList<>();
      golden
          .candidates()
          .forEach(
              (id, candidate) -> {
                double similarity = cosine.applyAsDouble(vacancy.getKey(), id);
                ofVacancy.add(
                    new Pair(
                        vacancy.getKey(),
                        id,
                        similarity,
                        golden.grade(vacancy.getKey(), id),
                        score(
                                candidate,
                                vacancy.getValue(),
                                similarity,
                                experiences.apply(vacancy.getKey(), id),
                                golden.today())
                            .overall()));
              });
      // Empates por identificador, para que el resultado no dependa del orden de lectura.
      List<Integer> ranked =
          ofVacancy.stream()
              .sorted(
                  Comparator.comparingDouble(Pair::score).reversed().thenComparing(Pair::candidate))
              .map(Pair::label)
              .toList();
      ndcg += RankingMetrics.ndcgAt(ranked, 10);
      precision += RankingMetrics.precisionAt(ranked, 3);
      pairs.addAll(ofVacancy);
    }
    int vacancies = golden.vacancies().size();
    return new Summary(ndcg / vacancies, precision / vacancies, pairs);
  }
}
