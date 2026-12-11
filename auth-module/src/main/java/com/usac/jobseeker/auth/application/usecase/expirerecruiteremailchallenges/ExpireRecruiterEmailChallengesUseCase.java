package com.usac.jobseeker.auth.application.usecase.expirerecruiteremailchallenges;

/** Vence los desafíos de correo cuya hora pasó y borra su dirección (ADR-0029 enmienda 1). */
public interface ExpireRecruiterEmailChallengesUseCase {

  /** Cuántos venció en esta pasada; si había más, la siguiente continúa. */
  int execute();
}
