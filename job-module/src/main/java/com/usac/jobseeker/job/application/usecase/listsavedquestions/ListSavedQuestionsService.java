package com.usac.jobseeker.job.application.usecase.listsavedquestions;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.application.support.QuestionOrigins;
import com.usac.jobseeker.job.application.support.SavedQuestionsStorePort;
import com.usac.jobseeker.job.domain.model.SavedQuestion;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * BR-APPQ-12: con empresa activa, la de la empresa; sin ella, la personal. Quien deja una empresa
 * deja de ver la suya, que se queda en la empresa.
 */
public class ListSavedQuestionsService implements ListSavedQuestionsUseCase {

  private static final String USE_CASE = "list_saved_questions";

  private final SavedQuestionsStorePort saved;
  private final QuestionOrigins origins;
  private final JobChange change;
  private final FeatureFlagsPort flags;
  private final UseCaseMetricsPort metrics;
  private final int limit;

  public ListSavedQuestionsService(
      SavedQuestionsStorePort saved,
      QuestionOrigins origins,
      JobChange change,
      FeatureFlagsPort flags,
      UseCaseMetricsPort metrics,
      int limit) {
    this.saved = Objects.requireNonNull(saved, "saved");
    this.origins = Objects.requireNonNull(origins, "origins");
    this.change = Objects.requireNonNull(change, "change");
    this.flags = Objects.requireNonNull(flags, "flags");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.limit = limit;
  }

  @Override
  @Transactional(readOnly = true)
  public SavedQuestionsView execute(AccountId recruiter) {
    change.requireRecruiter(USE_CASE, recruiter);
    SavedQuestionsStorePort.Bank bank = origins.bankOf(recruiter);
    List<SavedQuestion> found = saved.findBank(bank);
    metrics.count(USE_CASE, bank.company() ? "company" : "personal");
    return new SavedQuestionsView(
        found,
        bank.company(),
        flags.isEnabledFor(FeatureFlags.APPLICATION_QUESTIONS, recruiter),
        found.size() >= limit);
  }
}
