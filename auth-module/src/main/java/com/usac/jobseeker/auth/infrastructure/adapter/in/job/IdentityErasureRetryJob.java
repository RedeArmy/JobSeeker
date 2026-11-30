package com.usac.jobseeker.auth.infrastructure.adapter.in.job;

import com.usac.jobseeker.auth.application.usecase.retrypendingidentityerasures.RetryPendingIdentityErasuresUseCase;
import java.util.Objects;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Dispara el reintento de los borrados pendientes (BR-DATA-06). El `@Scheduled` vive aquí y no en
 * el caso de uso (ARCH-09). Cada hora: es una llamada por cuenta pendiente, que normalmente son
 * ninguna.
 */
public class IdentityErasureRetryJob {

  private final RetryPendingIdentityErasuresUseCase retry;

  public IdentityErasureRetryJob(RetryPendingIdentityErasuresUseCase retry) {
    this.retry = Objects.requireNonNull(retry, "retry");
  }

  @Scheduled(
      initialDelayString = "${jobseeker.auth.account-deletion.erasure-retry-initial-delay:5m}",
      fixedDelayString = "${jobseeker.auth.account-deletion.erasure-retry-interval:1h}")
  public void run() {
    retry.execute();
  }
}
