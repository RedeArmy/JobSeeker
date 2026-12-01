package com.usac.jobseeker.auth.application.usecase.submitsurvey;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Lo contestado. Una respuesta que falta llega como nulo, para poder decir cuál.
 *
 * @param susAnswers las diez afirmaciones, de 1 (nada de acuerdo) a 5
 * @param npsScore cuánto recomendaría el producto, de 0 a 10
 */
public record SubmitSurveyCommand(AccountId account, List<Integer> susAnswers, Integer npsScore) {
  public SubmitSurveyCommand {
    Objects.requireNonNull(account, "account");
    susAnswers = Collections.unmodifiableList(new ArrayList<>(susAnswers));
  }
}
