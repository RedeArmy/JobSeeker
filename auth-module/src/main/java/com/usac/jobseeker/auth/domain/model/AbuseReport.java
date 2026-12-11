package com.usac.jobseeker.auth.domain.model;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Una denuncia de abuso (REQ-P-05). El denunciado nunca sabe quién la hizo: este tipo solo lo ven
 * los operadores y su dueño.
 */
public record AbuseReport(
    UUID id,
    AccountId reporter,
    ReportTarget targetKind,
    UUID targetId,
    ReportReason reason,
    String note,
    ReportStatus status,
    Instant createdAt) {

  public static final int NOTE_MAX = 500;

  public AbuseReport {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(reporter, "reporter");
    Objects.requireNonNull(targetKind, "targetKind");
    Objects.requireNonNull(targetId, "targetId");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(createdAt, "createdAt");
  }

  /** Una denuncia nueva y abierta. */
  public static AbuseReport open(
      UUID id,
      AccountId reporter,
      ReportTarget kind,
      UUID target,
      ReportReason reason,
      String note,
      Instant now) {
    return new AbuseReport(
        id, reporter, kind, target, reason, cleanNote("note", note), ReportStatus.OPEN, now);
  }

  /** Texto opcional de hasta 500 caracteres, sin control salvo saltos de línea; vacío es nulo. */
  public static String cleanNote(String field, String raw) {
    String note = raw == null ? "" : raw.strip();
    if (note.isEmpty()) {
      return null;
    }
    if (note.length() > NOTE_MAX) {
      throw new ValidationFailedException(List.of(new FieldViolation(field, "TOO_LONG")));
    }
    if (note.chars()
        .anyMatch(c -> Character.isISOControl(c) && c != '\n' && c != '\r' && c != '\t')) {
      throw new ValidationFailedException(List.of(new FieldViolation(field, "INVALID_CHARACTERS")));
    }
    return note;
  }
}
