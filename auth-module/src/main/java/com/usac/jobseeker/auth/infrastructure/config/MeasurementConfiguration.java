package com.usac.jobseeker.auth.infrastructure.config;

import com.usac.jobseeker.auth.application.support.MeasurementPolicy;
import com.usac.jobseeker.auth.application.usecase.dismisssurvey.DismissSurveyService;
import com.usac.jobseeker.auth.application.usecase.dismisssurvey.DismissSurveyUseCase;
import com.usac.jobseeker.auth.application.usecase.getproductmetrics.GetProductMetricsService;
import com.usac.jobseeker.auth.application.usecase.getproductmetrics.GetProductMetricsUseCase;
import com.usac.jobseeker.auth.application.usecase.getsurveystate.GetSurveyStateService;
import com.usac.jobseeker.auth.application.usecase.getsurveystate.GetSurveyStateUseCase;
import com.usac.jobseeker.auth.application.usecase.recordactivity.RecordActivityService;
import com.usac.jobseeker.auth.application.usecase.recordactivity.RecordActivityUseCase;
import com.usac.jobseeker.auth.application.usecase.submitsurvey.SubmitSurveyService;
import com.usac.jobseeker.auth.application.usecase.submitsurvey.SubmitSurveyUseCase;
import com.usac.jobseeker.auth.application.usecase.unlinksurveyresponses.UnlinkSurveyResponsesService;
import com.usac.jobseeker.auth.application.usecase.unlinksurveyresponses.UnlinkSurveyResponsesUseCase;
import com.usac.jobseeker.auth.infrastructure.adapter.in.event.SurveyUnlinkConsumer;
import com.usac.jobseeker.auth.infrastructure.adapter.out.persistence.JdbcMeasurementRepository;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.security.OperatorPolicyPort;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

/** El cableado de la medición de producto (tdd/product-measurement.md). */
@Configuration
@EnableConfigurationProperties(MeasurementProperties.class)
class MeasurementConfiguration {

  @Bean
  MeasurementPolicy measurementPolicy(MeasurementProperties properties) {
    return new MeasurementPolicy(
        properties.surveyAfter(),
        properties.surveyEvery(),
        properties.activeFromDay(),
        properties.activeToDay());
  }

  @Bean
  JdbcMeasurementRepository measurementRepository(JdbcClient jdbc) {
    return new JdbcMeasurementRepository(jdbc);
  }

  @Bean
  RecordActivityUseCase recordActivityUseCase(JdbcMeasurementRepository repository) {
    return new RecordActivityService(repository, Clock.systemUTC());
  }

  @Bean
  GetSurveyStateUseCase getSurveyStateUseCase(
      JdbcMeasurementRepository repository, MeasurementPolicy policy) {
    return new GetSurveyStateService(repository, policy, Clock.systemUTC());
  }

  @Bean
  SubmitSurveyUseCase submitSurveyUseCase(
      JdbcMeasurementRepository repository,
      GetSurveyStateUseCase state,
      UseCaseMetricsPort metrics) {
    return new SubmitSurveyService(repository, state, metrics, Clock.systemUTC());
  }

  @Bean
  DismissSurveyUseCase dismissSurveyUseCase(
      JdbcMeasurementRepository repository, UseCaseMetricsPort metrics) {
    return new DismissSurveyService(repository, metrics, Clock.systemUTC());
  }

  @Bean
  UnlinkSurveyResponsesUseCase unlinkSurveyResponsesUseCase(
      JdbcMeasurementRepository repository, UseCaseMetricsPort metrics) {
    return new UnlinkSurveyResponsesService(repository, metrics);
  }

  @Bean
  SurveyUnlinkConsumer surveyUnlinkConsumer(UnlinkSurveyResponsesUseCase unlink) {
    return new SurveyUnlinkConsumer(unlink);
  }

  @Bean
  GetProductMetricsUseCase getProductMetricsUseCase(
      OperatorPolicyPort operators,
      JdbcMeasurementRepository repository,
      MeasurementPolicy policy,
      UseCaseMetricsPort metrics) {
    return new GetProductMetricsService(operators, repository, policy, metrics, Clock.systemUTC());
  }
}
