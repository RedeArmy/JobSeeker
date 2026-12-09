package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.error.FileRejectedException;
import com.usac.jobseeker.common.domain.error.FileRejectedException.Reason;
import com.usac.jobseeker.common.domain.error.UpstreamUnavailableException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.method.annotation.ExceptionHandlerMethodResolver;

class UploadRejectionsTest {

  // Los controladores heredan los manejadores de la interfaz: Spring debe encontrarlos allí.
  @Test
  void springFindsTheSharedHandlersOnBothScreens() {
    for (Class<?> screen :
        List.of(ApplyScreenController.class, FollowUpAnswerScreenController.class)) {
      var resolver = new ExceptionHandlerMethodResolver(screen);

      assertThat(resolver.resolveMethodByThrowable(new FileRejectedException(Reason.TOO_LARGE)))
          .as(screen.getSimpleName())
          .isNotNull();
      assertThat(
              resolver.resolveMethodByThrowable(new UpstreamUnavailableException("almacén", null)))
          .as(screen.getSimpleName())
          .isNotNull();
    }
  }

  @Test
  void eachScreenShowsTheNoticeInItsOwnErrorsZone() {
    UploadRejections rejections =
        (model, message) -> {
          model.addAttribute("errors", List.of(message));
          return "zona";
        };
    var page = new ExtendedModelMap();

    assertThat(rejections.storageDown(page)).isEqualTo("zona");
    assertThat(page).containsEntry("errors", List.of(AnswerUploads.STORAGE_DOWN));
    assertThat(rejections.fileRejected(new FileRejectedException(Reason.TOO_LARGE), page))
        .isEqualTo("zona");
  }
}
