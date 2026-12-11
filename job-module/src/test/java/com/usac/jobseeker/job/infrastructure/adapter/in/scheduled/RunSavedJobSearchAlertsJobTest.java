package com.usac.jobseeker.job.infrastructure.adapter.in.scheduled;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.usac.jobseeker.job.application.usecase.runsavedjobsearchalerts.RunSavedJobSearchAlertsUseCase;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class RunSavedJobSearchAlertsJobTest {

  @Test
  void eachRunChecksOnceAndAFailureDoesNotEscapeTheScheduler() {
    var calls = new AtomicInteger();
    new RunSavedJobSearchAlertsJob(
            () -> {
              calls.incrementAndGet();
              return new RunSavedJobSearchAlertsUseCase.Result(0, 0, 0);
            })
        .run();
    var failing =
        new RunSavedJobSearchAlertsJob(
            () -> {
              throw new IllegalStateException("base no disponible");
            });

    assertThat(calls).hasValue(1);
    assertThatCode(failing::run).doesNotThrowAnyException();
  }
}
