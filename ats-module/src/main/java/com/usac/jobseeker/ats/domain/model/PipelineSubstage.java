package com.usac.jobseeker.ats.domain.model;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Un estado interno del reclutador dentro de una columna pública (BR-TRACK-03), por ejemplo
 * «Pendiente de aprobar sueldo» dentro de `OFFER`. El candidato nunca lo ve: ve la columna.
 */
public record PipelineSubstage(
    UUID id, UUID jobPostingId, PipelineStage stage, String name, int position, Instant createdAt) {

  public static final int NAME_MAX = 60;

  /** Topes contra el abuso, no reglas de negocio: un tablero con más es ilegible. */
  public static final int MAX_PER_STAGE = 8;

  public static final int MAX_PER_JOB = 24;

  public PipelineSubstage {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
    Objects.requireNonNull(stage, "stage");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(createdAt, "createdAt");
  }

  /** Normaliza y valida el nombre: una línea, sin espacios sobrantes, de 1 a 60 caracteres. */
  public static String cleanName(String raw) {
    String name = raw == null ? "" : raw.strip();
    if (name.isEmpty()) {
      throw invalid("REQUIRED");
    }
    if (name.length() > NAME_MAX) {
      throw invalid("TOO_LONG");
    }
    if (name.chars().anyMatch(Character::isISOControl)) {
      throw invalid("INVALID_CHARACTERS");
    }
    return name;
  }

  public PipelineSubstage renamed(String raw) {
    return new PipelineSubstage(id, jobPostingId, stage, cleanName(raw), position, createdAt);
  }

  private static ValidationFailedException invalid(String rule) {
    return new ValidationFailedException(List.of(new FieldViolation("name", rule)));
  }
}
