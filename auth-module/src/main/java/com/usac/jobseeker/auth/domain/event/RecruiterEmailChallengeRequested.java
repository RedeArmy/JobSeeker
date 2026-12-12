package com.usac.jobseeker.auth.domain.event;

import java.util.UUID;

/**
 * Se pidió verificar un correo corporativo (ADR-0029 enmienda 1). El evento lleva **solo el
 * identificador del desafío**: la dirección es un dato personal y no viaja por la bandeja
 * (ADR-0016); el consumidor la lee de la fila.
 */
public final class RecruiterEmailChallengeRequested {

  public static final String AGGREGATE_TYPE = "recruiter_email_challenge";
  public static final String EVENT_TYPE = "auth.recruiter_email_challenge_requested";

  private RecruiterEmailChallengeRequested() {}

  /** El JSON de la carga: un UUID, sin nada que escapar. */
  public static String payload(UUID challengeId) {
    return "{\"challengeId\":\"" + challengeId + "\"}";
  }
}
