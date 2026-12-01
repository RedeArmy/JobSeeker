package com.usac.jobseeker.auth.application.usecase.submitsurvey;

import com.usac.jobseeker.auth.application.support.SurveyStorePort;
import com.usac.jobseeker.auth.application.usecase.getsurveystate.GetSurveyStateQuery;
import com.usac.jobseeker.auth.application.usecase.getsurveystate.GetSurveyStateUseCase;
import com.usac.jobseeker.auth.application.usecase.getsurveystate.SurveyState;
import com.usac.jobseeker.auth.domain.service.SurveyStatistics;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Como mucho una respuesta
 * por plazo: dos envíos a la vez se serializan y el segundo se rechaza.
 */
public class SubmitSurveyService implements SubmitSurveyUseCase {

  private static final String USE_CASE = "submit_survey";

  private final SurveyStorePort surveys;
  private final GetSurveyStateUseCase state;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;

  public SubmitSurveyService(
      SurveyStorePort surveys,
      GetSurveyStateUseCase state,
      UseCaseMetricsPort metrics,
      Clock clock) {
    this.surveys = Objects.requireNonNull(surveys, "surveys");
    this.state = Objects.requireNonNull(state, "state");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public void execute(SubmitSurveyCommand command) {
    validate(command);
    surveys.lock(command.account());
    SurveyState current = state.execute(new GetSurveyStateQuery(command.account()));
    if (current == SurveyState.TOO_NEW || current == SurveyState.ANSWERED) {
      metrics.count(USE_CASE, "not_due");
      throw new InvalidStateException();
    }
    var respondent = surveys.respondent(command.account()).orElseThrow(InvalidStateException::new);
    surveys.insert(
        new SurveyStorePort.Response(
            command.account(),
            respondent.candidate(),
            respondent.recruiter(),
            command.susAnswers(),
            SurveyStatistics.susScore(command.susAnswers()),
            command.npsScore(),
            clock.instant()));
    metrics.count(USE_CASE, "answered");
  }

  private static void validate(SubmitSurveyCommand command) {
    List<FieldViolation> violations = new ArrayList<>();
    if (command.susAnswers().size() != SurveyStatistics.SUS_ITEMS) {
      violations.add(new FieldViolation("susAnswers", "REQUIRED"));
    }
    for (int i = 0; i < command.susAnswers().size(); i++) {
      check("q" + (i + 1), command.susAnswers().get(i), 1, 5, violations);
    }
    check("nps", command.npsScore(), 0, 10, violations);
    if (!violations.isEmpty()) {
      throw new ValidationFailedException(violations);
    }
  }

  private static void check(
      String field, Integer value, int min, int max, List<FieldViolation> violations) {
    if (value == null) {
      violations.add(new FieldViolation(field, "REQUIRED"));
    } else if (value < min || value > max) {
      violations.add(new FieldViolation(field, "OUT_OF_RANGE"));
    }
  }
}
