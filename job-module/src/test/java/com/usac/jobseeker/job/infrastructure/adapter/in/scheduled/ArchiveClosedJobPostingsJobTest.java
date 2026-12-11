package com.usac.jobseeker.job.infrastructure.adapter.in.scheduled;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.usac.jobseeker.job.application.usecase.archiveexpiredclosedjobpostings.ArchiveExpiredClosedJobPostingsUseCase;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ArchiveClosedJobPostingsJobTest {

  @Test
  void eachRunArchivesOnce() {
    var calls = new AtomicInteger();
    var job =
        new ArchiveClosedJobPostingsJob(
            () -> {
              calls.incrementAndGet();
              return new ArchiveExpiredClosedJobPostingsUseCase.Result(0, 0);
            });

    job.run();

    assertThat(calls).hasValue(1);
  }

  // Un fallo no tumba el planificador: se registra y la hora siguiente se repite.
  @Test
  void aFailureDoesNotEscapeTheScheduler() {
    var job =
        new ArchiveClosedJobPostingsJob(
            () -> {
              throw new IllegalStateException("base no disponible");
            });

    assertThatCode(job::run).doesNotThrowAnyException();
  }
}
