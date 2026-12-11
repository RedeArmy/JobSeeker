package com.usac.jobseeker.auth.application.usecase.sendrecruiteremailchallenge;

import com.usac.jobseeker.auth.application.support.RecruiterEmailChallengeStorePort;
import com.usac.jobseeker.auth.application.support.RecruiterEmailComposer;
import com.usac.jobseeker.auth.application.support.RecruiterEmailTokenPort;
import com.usac.jobseeker.auth.domain.model.RecruiterEmailChallenge;
import com.usac.jobseeker.common.application.mail.EmailSenderPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). No es transaccional: el
 * envío puede tardar y no debe retener una conexión (ADR-0016). Al enviar se **borra la dirección**
 * de la fila; si el proceso cae entre enviar y guardarlo, el reintento repite el correo (entrega al
 * menos una vez), que es preferible a perderlo.
 */
public class SendRecruiterEmailChallengeService implements SendRecruiterEmailChallengeUseCase {

  private static final String USE_CASE = "send_recruiter_email_challenge";

  private final RecruiterEmailChallengeStorePort challenges;
  private final RecruiterEmailTokenPort tokens;
  private final RecruiterEmailComposer composer;
  private final EmailSenderPort sender;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;

  public SendRecruiterEmailChallengeService(
      RecruiterEmailChallengeStorePort challenges,
      RecruiterEmailTokenPort tokens,
      RecruiterEmailComposer composer,
      EmailSenderPort sender,
      UseCaseMetricsPort metrics,
      Clock clock) {
    this.challenges = Objects.requireNonNull(challenges, "challenges");
    this.tokens = Objects.requireNonNull(tokens, "tokens");
    this.composer = Objects.requireNonNull(composer, "composer");
    this.sender = Objects.requireNonNull(sender, "sender");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Result execute(UUID challengeId) {
    Instant now = clock.instant();
    Optional<RecruiterEmailChallenge> found = challenges.findById(challengeId);
    if (found.isEmpty() || !found.get().isLiveAt(now) || found.get().address() == null) {
      metrics.count(USE_CASE, "skipped");
      return Result.SKIPPED;
    }
    if (!sender.isAvailable() || !composer.ready()) {
      metrics.count(USE_CASE, "not_configured");
      return Result.NOT_CONFIGURED;
    }
    RecruiterEmailChallenge challenge = found.get();
    long hours = Math.max(1, Duration.between(now, challenge.expiresAt()).toHours());
    sender.send(
        composer.compose(
            challenge.address(), tokens.issue(challenge.id(), challenge.account()), hours));
    challenges.markSent(challenge.id(), now);
    metrics.count(USE_CASE, "sent");
    return Result.SENT;
  }
}
