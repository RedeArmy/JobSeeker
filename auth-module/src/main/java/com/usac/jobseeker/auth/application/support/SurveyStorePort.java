package com.usac.jobseeker.auth.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Las encuestas de una cuenta (tdd/product-measurement.md §6). */
public interface SurveyStorePort {

  /** Cuándo se registró la cuenta y con qué capacidades. */
  record Respondent(Instant createdAt, boolean candidate, boolean recruiter) {}

  record Response(
      AccountId account,
      boolean asCandidate,
      boolean asRecruiter,
      List<Integer> susAnswers,
      double susScore,
      int npsScore,
      Instant answeredAt) {
    public Response {
      susAnswers = List.copyOf(susAnswers);
    }
  }

  Optional<Respondent> respondent(AccountId account);

  Optional<Instant> lastAnswer(AccountId account);

  Optional<Instant> lastDismissal(AccountId account);

  /** Serializa las respuestas de una cuenta hasta el final de la transacción. */
  void lock(AccountId account);

  void insert(Response response);

  void dismiss(AccountId account, Instant at);

  /** Borra el vínculo de las respuestas con la cuenta; devuelve cuántas. */
  int unlink(AccountId account);
}
