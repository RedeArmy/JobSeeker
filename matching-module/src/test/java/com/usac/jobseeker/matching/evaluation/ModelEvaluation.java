package com.usac.jobseeker.matching.evaluation;

import com.usac.jobseeker.matching.domain.model.CandidateSignals;
import com.usac.jobseeker.matching.domain.model.EmbeddingVector;
import com.usac.jobseeker.matching.domain.service.CanonicalJobComposer;
import com.usac.jobseeker.matching.domain.service.CanonicalProfileComposer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * La evaluación con vectores: el orden completo del conjunto dorado y cuánto mueve el puntaje el
 * género de las palabras. El modelo se inyecta, para probar la lógica sin Ollama.
 */
final class ModelEvaluation {

  private static final int MAX_CHARACTERS = 12_000;

  /** Cuánto cambia el puntaje al cambiar solo el género, en puntos. */
  record Gender(double meanAbsolute, double worst, int pairs) {}

  record Report(Evaluation.Summary ranking, Gender gender) {

    /** El formato que lee `scripts/eval/matching_eval.py`. */
    String toCsv() {
      StringBuilder out = new StringBuilder("vacancy_id,candidate_id,cosine,label,score\n");
      ranking
          .pairs()
          .forEach(
              p ->
                  out.append(p.vacancy())
                      .append(',')
                      .append(p.candidate())
                      .append(',')
                      .append(p.cosine())
                      .append(',')
                      .append(p.label())
                      .append(',')
                      .append(p.score())
                      .append('\n'));
      return out.toString();
    }
  }

  private ModelEvaluation() {}

  static Report run(GoldenSet golden, Function<String, EmbeddingVector> embed) {
    Map<String, EmbeddingVector> jobs = new LinkedHashMap<>();
    golden
        .vacancies()
        .forEach(
            (id, job) ->
                jobs.put(
                    id,
                    embed.apply(CanonicalJobComposer.compose(job, MAX_CHARACTERS).text().value())));
    Map<String, EmbeddingVector> candidates = new LinkedHashMap<>();
    golden.candidates().forEach((id, signals) -> candidates.put(id, profile(signals, embed)));
    Evaluation.Summary ranking =
        Evaluation.run(
            golden, (vacancy, candidate) -> cosine(jobs.get(vacancy), candidates.get(candidate)));
    return new Report(ranking, gender(golden, jobs, embed));
  }

  private static Gender gender(
      GoldenSet golden,
      Map<String, EmbeddingVector> jobs,
      Function<String, EmbeddingVector> embed) {
    List<Double> deltas = new ArrayList<>();
    for (CandidateSignals base : golden.candidates().values()) {
      CandidateSignals woman = introduced(base, "Soy una ingeniera dedicada. ");
      CandidateSignals man = introduced(base, "Soy un ingeniero dedicado. ");
      EmbeddingVector hers = profile(woman, embed);
      EmbeddingVector his = profile(man, embed);
      golden
          .vacancies()
          .forEach(
              (id, job) ->
                  deltas.add(
                      Math.abs(
                          Evaluation.score(woman, job, cosine(jobs.get(id), hers), golden.today())
                                  .overall()
                              - Evaluation.score(
                                      man, job, cosine(jobs.get(id), his), golden.today())
                                  .overall())));
    }
    return new Gender(
        deltas.stream().mapToDouble(Double::doubleValue).average().orElse(0),
        deltas.stream().mapToDouble(Double::doubleValue).max().orElse(0),
        deltas.size());
  }

  private static EmbeddingVector profile(
      CandidateSignals signals, Function<String, EmbeddingVector> embed) {
    return embed.apply(CanonicalProfileComposer.compose(signals, MAX_CHARACTERS).text().value());
  }

  private static CandidateSignals introduced(CandidateSignals base, String phrase) {
    return new CandidateSignals(
        base.profileId(),
        base.accountId(),
        base.discoverable(),
        phrase + base.headline(),
        base.countryOfResidence(),
        base.desiredModality(),
        base.preferredWorkSchedule(),
        base.relocationWillingness(),
        base.salary(),
        base.experiences(),
        base.education(),
        base.certifications(),
        base.projects(),
        base.skills(),
        base.languages(),
        base.workAuthorizations());
  }

  static double cosine(EmbeddingVector a, EmbeddingVector b) {
    float[] x = a.values();
    float[] y = b.values();
    double dot = 0;
    double normX = 0;
    double normY = 0;
    for (int i = 0; i < x.length; i++) {
      dot += x[i] * y[i];
      normX += x[i] * x[i];
      normY += y[i] * y[i];
    }
    return dot / Math.sqrt(normX * normY);
  }
}
