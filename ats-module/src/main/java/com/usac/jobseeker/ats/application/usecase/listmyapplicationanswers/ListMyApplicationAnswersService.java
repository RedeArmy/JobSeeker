package com.usac.jobseeker.ats.application.usecase.listmyapplicationanswers;

import com.usac.jobseeker.ats.application.support.AnswerFileStorePort;
import com.usac.jobseeker.ats.application.support.AnswerFileViews;
import com.usac.jobseeker.ats.application.support.ApplicationAnswersStorePort;
import com.usac.jobseeker.ats.application.support.ApplicationStorePort;
import com.usac.jobseeker.ats.domain.model.ApplicationAnswer;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.QuestionType;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

public class ListMyApplicationAnswersService implements ListMyApplicationAnswersUseCase {

  private static final String USE_CASE = "list_my_application_answers";

  private final ApplicationStorePort store;
  private final ApplicationAnswersStorePort answers;
  private final AnswerFileStorePort files;
  private final UseCaseMetricsPort metrics;

  public ListMyApplicationAnswersService(
      ApplicationStorePort store,
      ApplicationAnswersStorePort answers,
      AnswerFileStorePort files,
      UseCaseMetricsPort metrics) {
    this.store = Objects.requireNonNull(store, "store");
    this.answers = Objects.requireNonNull(answers, "answers");
    this.files = Objects.requireNonNull(files, "files");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional(readOnly = true)
  public List<MyApplicationAnswer> execute(AccountId candidate, UUID applicationId) {
    ApplicationId id = new ApplicationId(applicationId);
    store
        .findById(id)
        .filter(a -> a.candidateAccountId().equals(candidate))
        .orElseThrow(
            () -> {
              metrics.count(USE_CASE, "not_found");
              return new NotFoundException();
            });
    metrics.count(USE_CASE, "found");
    List<ApplicationAnswer> stored = answers.findByApplication(id);
    var shown =
        AnswerFileViews.lookup(
            files,
            stored.stream()
                .filter(a -> a.question().type() == QuestionType.FILE_UPLOAD)
                .map(ApplicationAnswer::value)
                .toList());
    return stored.stream()
        .map(a -> MyApplicationAnswer.of(a).withFile(AnswerFileViews.of(shown, a.value())))
        .toList();
  }
}
