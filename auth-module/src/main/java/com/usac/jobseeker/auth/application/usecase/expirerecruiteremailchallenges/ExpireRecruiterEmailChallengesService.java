package com.usac.jobseeker.auth.application.usecase.expirerecruiteremailchallenges;

import com.usac.jobseeker.auth.application.support.RecruiterEmailChallengeStorePort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import java.time.Clock;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Una dirección que nunca se
 * confirmó no debe quedar guardada: al vencer el desafío se borra. Es idempotente.
 */
public class ExpireRecruiterEmailChallengesService
    implements ExpireRecruiterEmailChallengesUseCase {

  private static final String USE_CASE = "expire_recruiter_email_challenges";

  private final RecruiterEmailChallengeStorePort challenges;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;
  private final int batchSize;

  public ExpireRecruiterEmailChallengesService(
      RecruiterEmailChallengeStorePort challenges,
      UseCaseMetricsPort metrics,
      Clock clock,
      int batchSize) {
    this.challenges = Objects.requireNonNull(challenges, "challenges");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
    if (batchSize <= 0) {
      throw new IllegalArgumentException("batchSize debe ser positivo");
    }
    this.batchSize = batchSize;
  }

  @Override
  @Transactional
  public int execute() {
    int expired = challenges.expireDue(clock.instant(), batchSize);
    metrics.count(USE_CASE, expired > 0 ? "expired" : "nothing");
    return expired;
  }
}
