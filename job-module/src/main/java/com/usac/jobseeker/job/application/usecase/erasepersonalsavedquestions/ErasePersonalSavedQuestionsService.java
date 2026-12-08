package com.usac.jobseeker.job.application.usecase.erasepersonalsavedquestions;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.SavedQuestionsStorePort;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/** Idempotente: un evento repetido (ADR-0016) ya no encuentra nada que borrar. */
public class ErasePersonalSavedQuestionsService implements ErasePersonalSavedQuestionsUseCase {

  private static final String USE_CASE = "erase_personal_saved_questions";

  private final SavedQuestionsStorePort saved;
  private final UseCaseMetricsPort metrics;

  public ErasePersonalSavedQuestionsService(
      SavedQuestionsStorePort saved, UseCaseMetricsPort metrics) {
    this.saved = Objects.requireNonNull(saved, "saved");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional
  public void execute(AccountId account) {
    int erased = saved.deletePersonal(account);
    metrics.count(USE_CASE, erased == 0 ? "nothing" : "erased");
  }
}
