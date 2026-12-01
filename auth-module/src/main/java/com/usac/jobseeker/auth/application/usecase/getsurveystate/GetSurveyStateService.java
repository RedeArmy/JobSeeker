package com.usac.jobseeker.auth.application.usecase.getsurveystate;

import com.usac.jobseeker.auth.application.support.MeasurementPolicy;
import com.usac.jobseeker.auth.application.support.SurveyStorePort;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Se consulta al pintar el
 * inicio, así que solo lee.
 */
public class GetSurveyStateService implements GetSurveyStateUseCase {

  private final SurveyStorePort surveys;
  private final MeasurementPolicy policy;
  private final Clock clock;

  public GetSurveyStateService(SurveyStorePort surveys, MeasurementPolicy policy, Clock clock) {
    this.surveys = Objects.requireNonNull(surveys, "surveys");
    this.policy = Objects.requireNonNull(policy, "policy");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional(readOnly = true)
  public SurveyState execute(GetSurveyStateQuery query) {
    var respondent = surveys.respondent(query.account()).orElseThrow(NotFoundException::new);
    Instant now = clock.instant();
    if (respondent.createdAt().plus(policy.surveyAfter()).isAfter(now)) {
      return SurveyState.TOO_NEW;
    }
    Instant since = now.minus(policy.surveyEvery());
    if (surveys.lastAnswer(query.account()).filter(at -> at.isAfter(since)).isPresent()) {
      return SurveyState.ANSWERED;
    }
    boolean dismissed =
        surveys.lastDismissal(query.account()).filter(at -> at.isAfter(since)).isPresent();
    return dismissed ? SurveyState.DISMISSED : SurveyState.DUE;
  }
}
