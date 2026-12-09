package com.usac.jobseeker.ats.application.usecase.eraseapplicationanswers;

import com.usac.jobseeker.ats.application.support.ApplicationAnswersStorePort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

public class EraseApplicationAnswersService implements EraseApplicationAnswersUseCase {

  private static final String USE_CASE = "erase_application_answers";

  private final ApplicationAnswersStorePort answers;
  private final UseCaseMetricsPort metrics;

  public EraseApplicationAnswersService(
      ApplicationAnswersStorePort answers, UseCaseMetricsPort metrics) {
    this.answers = Objects.requireNonNull(answers, "answers");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  // Idempotente: una segunda entrega del evento no encuentra nada que vaciar.
  @Override
  @Transactional
  public void execute(AccountId candidate) {
    metrics.count(USE_CASE, answers.eraseAnswersOf(candidate) > 0 ? "erased" : "nothing");
  }
}
