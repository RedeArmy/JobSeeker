package com.usac.jobseeker.app.infrastructure.measurement;

import com.usac.jobseeker.auth.application.usecase.recordactivity.RecordActivityUseCase;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Registra la anotación de actividad sobre la web y la API. */
@Configuration
class MeasurementWebConfiguration implements WebMvcConfigurer {

  private final RecordActivityUseCase activity;

  MeasurementWebConfiguration(RecordActivityUseCase activity) {
    this.activity = activity;
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry
        .addInterceptor(new ActivityInterceptor(activity))
        .addPathPatterns("/app/**", "/api/v1/**");
  }
}
