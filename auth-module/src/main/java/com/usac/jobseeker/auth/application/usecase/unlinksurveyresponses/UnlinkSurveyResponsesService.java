package com.usac.jobseeker.auth.application.usecase.unlinksurveyresponses;

import com.usac.jobseeker.auth.application.support.SurveyStorePort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Repetirlo no cambia nada.
 */
public class UnlinkSurveyResponsesService implements UnlinkSurveyResponsesUseCase {

  private final SurveyStorePort surveys;
  private final UseCaseMetricsPort metrics;

  public UnlinkSurveyResponsesService(SurveyStorePort surveys, UseCaseMetricsPort metrics) {
    this.surveys = Objects.requireNonNull(surveys, "surveys");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional
  public void execute(UnlinkSurveyResponsesCommand command) {
    int unlinked = surveys.unlink(command.account());
    metrics.count("unlink_survey_responses", unlinked > 0 ? "unlinked" : "none");
  }
}
