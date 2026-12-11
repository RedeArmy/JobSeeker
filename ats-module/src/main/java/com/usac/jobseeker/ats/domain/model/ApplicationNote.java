package com.usac.jobseeker.ats.domain.model;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Una nota interna del reclutador sobre una postulación (REQ-R-02). El candidato nunca la ve. Al
 * anonimizar al candidato el texto queda vacío y `erased` es verdadero (BR-DATA-05).
 */
public record ApplicationNote(
    UUID id,
    UUID applicationId,
    AccountId author,
    String body,
    Instant createdAt,
    Instant updatedAt,
    boolean erased) {

  public static final int BODY_MAX = 2000;

  public ApplicationNote {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(applicationId, "applicationId");
    Objects.requireNonNull(author, "author");
    Objects.requireNonNull(body, "body");
    Objects.requireNonNull(createdAt, "createdAt");
    Objects.requireNonNull(updatedAt, "updatedAt");
  }

  /** Normaliza y valida el texto: varias líneas, de 1 a 2 000 caracteres y sin control. */
  public static String cleanBody(String raw) {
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

  public boolean isBy(AccountId account) {
    return author.equals(account);
  }

  private static ValidationFailedException invalid(String rule) {
    return new ValidationFailedException(List.of(new FieldViolation("body", rule)));
  }
}
