package com.usac.jobseeker.job.application.usecase.getapplicationquestions;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.job.application.support.ApplicationQuestionsStorePort;
import com.usac.jobseeker.job.application.support.ApplicationQuestionsView;
import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.domain.model.JobPosting;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Solo el dueño: para
 * cualquier otro la vacante no existe (404), como en el resto de `job` (TDD de job §5, regla 2).
 * Leer no depende de la bandera: con ella apagada, el dueño sigue viendo lo que su vacante
 * pregunta.
 */
public class GetApplicationQuestionsService implements GetApplicationQuestionsUseCase {

  private static final String USE_CASE = "get_application_questions";

  private final ApplicationQuestionsStorePort questions;
  private final JobChange change;
  private final FeatureFlagsPort flags;
  private final UseCaseMetricsPort metrics;

  public GetApplicationQuestionsService(
      ApplicationQuestionsStorePort questions,
      JobChange change,
      FeatureFlagsPort flags,
      UseCaseMetricsPort metrics) {
    this.questions = Objects.requireNonNull(questions, "questions");
    this.change = Objects.requireNonNull(change, "change");
    this.flags = Objects.requireNonNull(flags, "flags");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional(readOnly = true)
  public ApplicationQuestionsView execute(GetApplicationQuestionsQuery query) {
    change.requireRecruiter(USE_CASE, query.owner());
    JobPosting posting = change.requireOwned(USE_CASE, query.owner(), query.id());
    metrics.count(USE_CASE, "found");
    return new ApplicationQuestionsView(
        posting,
        questions.findByPosting(posting.id()),
        flags.isEnabledFor(FeatureFlags.APPLICATION_QUESTIONS, query.owner()));
  }
}
