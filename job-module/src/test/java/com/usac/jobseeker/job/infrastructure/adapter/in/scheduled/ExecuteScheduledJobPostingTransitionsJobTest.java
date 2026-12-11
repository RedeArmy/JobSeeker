package com.usac.jobseeker.job.infrastructure.adapter.in.scheduled;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.usac.jobseeker.job.application.usecase.executescheduledjobpostingtransitions.ExecuteScheduledJobPostingTransitionsUseCase.Result;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ExecuteScheduledJobPostingTransitionsJobTest {

  @Test
  void eachRunExecutesOnePass() {
    var calls = new AtomicInteger();
    var job =
        new ExecuteScheduledJobPostingTransitionsJob(
            () -> {
              calls.incrementAndGet();
              return new Result(0, 0, 0);
            });

    job.run();

    assertThat(calls).hasValue(1);
  }

  // Un fallo no tumba el planificador: se registra y el minuto siguiente se repite.
  @Test
  void aFailureDoesNotEscapeTheScheduler() {
    var job =
        new ExecuteScheduledJobPostingTransitionsJob(
            () -> {
              throw new IllegalStateException("base no disponible");
            });

    assertThatCode(job::run).doesNotThrowAnyException();
  }
}
