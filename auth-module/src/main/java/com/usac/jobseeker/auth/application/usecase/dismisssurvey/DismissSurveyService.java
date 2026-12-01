package com.usac.jobseeker.auth.application.usecase.dismisssurvey;

import com.usac.jobseeker.auth.application.support.SurveyStorePort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import java.time.Clock;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class DismissSurveyService implements DismissSurveyUseCase {

  private final SurveyStorePort surveys;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;

  public DismissSurveyService(SurveyStorePort surveys, UseCaseMetricsPort metrics, Clock clock) {
    this.surveys = Objects.requireNonNull(surveys, "surveys");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public void execute(DismissSurveyCommand command) {
    surveys.dismiss(command.account(), clock.instant());
    metrics.count("dismiss_survey", "dismissed");
  }
}
