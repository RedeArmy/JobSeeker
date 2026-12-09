package com.usac.jobseeker.job.application.usecase.suggestquestionlink;

import com.usac.jobseeker.job.domain.model.ProfileField;
import java.util.List;

/**
 * Lo sugerido para una pregunta (BR-APPQ-04). Nunca se aplica solo: el reclutador elige y entonces
 * el vínculo queda `AI_SUGGESTED_ACCEPTED`.
 *
 * @param available falso si el modelo no respondió: la pantalla lo dice y se vincula a mano
 */
public record QuestionLinkSuggestions(boolean available, List<Suggested> suggestions) {

  public QuestionLinkSuggestions {
    suggestions = List.copyOf(suggestions);
  }

  /** Un campo sugerido y su parecido con la pregunta (coseno, solo para ordenar). */
  public record Suggested(ProfileField field, double similarity) {}
}
