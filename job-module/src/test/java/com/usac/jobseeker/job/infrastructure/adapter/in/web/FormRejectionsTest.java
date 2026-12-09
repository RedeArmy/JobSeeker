package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BindException;
import org.springframework.web.method.annotation.ExceptionHandlerMethodResolver;

class FormRejectionsTest {

  // Los controladores heredan los manejadores de la interfaz: Spring debe encontrarlos allí.
  @Test
  void springFindsTheSharedHandlersOnBothControllers() {
    for (Class<?> controller :
        List.of(JobManagementScreenController.class, ApplicationQuestionScreenController.class)) {
      var resolver = new ExceptionHandlerMethodResolver(controller);

      assertThat(resolver.resolveMethodByThrowable(new BindException(new Object(), "form")))
          .as(controller.getSimpleName())
          .isNotNull();
      assertThat(resolver.resolveMethodByThrowable(new StaleStateException()))
          .as(controller.getSimpleName())
          .isNotNull();
    }
  }

  @Test
  void theSharedMessagesReplaceOnlyTheErrorsZone() {
    var model = new ExtendedModelMap();
    var rejections = new FormRejections() {};

    assertThat(rejections.unreadable(model)).isEqualTo("job/manage :: errors");
    assertThat(model).containsEntry("errors", JobMessages.UNREADABLE_FORM);
    assertThat(rejections.stale(model)).isEqualTo("job/manage :: errors");
    assertThat(model).containsEntry("errors", JobMessages.STALE_POSTING);
    assertThat(
            rejections.invalid(
                new ValidationFailedException(List.of(new FieldViolation("title", "REQUIRED"))),
                model))
        .isEqualTo("job/manage :: errors");
  }
}
