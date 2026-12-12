package com.usac.jobseeker.auth.infrastructure.adapter.in.job;

import com.usac.jobseeker.auth.application.usecase.expirerecruiteremailchallenges.ExpireRecruiterEmailChallengesUseCase;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Dispara el vencimiento de los desafíos de correo (ADR-0029 enmienda 1). El `@Scheduled` vive aquí
 * y no en el caso de uso (ARCH-09). Cada diez minutos: una dirección sin confirmar no debe quedar
 * guardada, pero tampoco hace falta apurarse; el planificador arrienda el trabajo para que dos
 * instancias no lo repitan.
 */
public class ExpireRecruiterEmailChallengesJob {

  private static final Logger LOG =
      LoggerFactory.getLogger(ExpireRecruiterEmailChallengesJob.class);

  private final ExpireRecruiterEmailChallengesUseCase expire;

  public ExpireRecruiterEmailChallengesJob(ExpireRecruiterEmailChallengesUseCase expire) {
    this.expire = Objects.requireNonNull(expire, "expire");
  }

  // Un fallo (la base no responde) no debe tumbar el planificador: se registra y la pasada
  // siguiente se repite.
  @SuppressWarnings("PMD.AvoidCatchingGenericException")
  @Scheduled(
      initialDelayString = "${jobseeker.auth.verification.expiry-initial-delay:2m}",
      fixedDelayString = "${jobseeker.auth.verification.expiry-interval:10m}")
  public void run() {
    try {
      expire.execute();
    } catch (RuntimeException failure) {
      LOG.error("event=recruiter_email_expiry_failed Falló el vencimiento de desafíos", failure);
    }
  }
}
