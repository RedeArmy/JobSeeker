package com.usac.jobseeker.ats.application.usecase.answerfollowup;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Las respuestas del candidato, por posición de la pregunta (BR-FUP-04).
 *
 * @param answers cada posición con sus valores: uno para casi todas, varios para opción múltiple
 */
public record AnswerFollowUpCommand(
    AccountId candidate, UUID followUpId, Map<Integer, List<String>> answers) {

  public AnswerFollowUpCommand {
    Objects.requireNonNull(candidate, "candidate");
    Objects.requireNonNull(followUpId, "followUpId");
    answers = answers == null ? Map.of() : new java.util.HashMap<>(answers);
  }
}
