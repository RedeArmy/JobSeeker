package com.usac.jobseeker.job.application.usecase.suggestquestionlink;

import java.util.List;
import java.util.Optional;

/**
 * Los campos del perfil que más se parecen al texto de una pregunta (BR-APPQ-04). Lo implementa
 * `matching`, que tiene el modelo de embeddings: `job` no puede depender de él (ciclo, TDD de job
 * §10.7), igual que `JobSemanticRankingPort`.
 */
public interface QuestionFieldSuggestionPort {

  /**
   * @return de la más parecida a la menos, solo por encima del umbral; vacío (el `Optional`) si
   *     ahora no se puede saber
   */
  Optional<List<Suggestion>> suggest(String prompt);

  /**
   * @param field el nombre de un {@code ProfileField}
   * @param similarity el coseno, de 0 a 1; sirve para ordenar, no es una probabilidad
   */
  record Suggestion(String field, double similarity) {}

  /** Sin `matching`: nunca hay sugerencia, y configurar sigue funcionando. */
  QuestionFieldSuggestionPort NONE = prompt -> Optional.empty();
}
