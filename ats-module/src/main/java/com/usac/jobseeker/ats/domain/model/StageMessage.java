package com.usac.jobseeker.ats.domain.model;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.util.List;

/**
 * El texto que el reclutador deja para el candidato en una columna (REQ-R-06). Solo texto plano:
 * quien lo lee lo ve tal cual, sin interpretar nada.
 */
public final class StageMessage {

  public static final int BODY_MAX = 500;

  private StageMessage() {}

  /** Normaliza y valida: de 1 a 500 caracteres, varias líneas, sin caracteres de control. */
  public static String clean(String raw) {
    String body = raw == null ? "" : raw.strip();
    if (body.isEmpty()) {
      throw invalid("REQUIRED");
    }
    if (body.length() > BODY_MAX) {
      throw invalid("TOO_LONG");
    }
    if (body.chars()
        .anyMatch(c -> Character.isISOControl(c) && c != '\n' && c != '\r' && c != '\t')) {
      throw invalid("INVALID_CHARACTERS");
    }
    return body;
  }

  private static ValidationFailedException invalid(String rule) {
    return new ValidationFailedException(List.of(new FieldViolation("body", rule)));
  }
}
