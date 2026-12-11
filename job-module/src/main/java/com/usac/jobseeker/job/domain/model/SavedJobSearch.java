package com.usac.jobseeker.job.domain.model;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Una búsqueda de vacantes que una persona guardó para recibir un aviso (REQ-C-02): texto,
 * modalidad y país, con una frecuencia. Debe tener al menos un criterio: una búsqueda sin nada
 * avisaría de toda vacante nueva.
 */
public record SavedJobSearch(
    UUID id,
    AccountId account,
    String text,
    WorkModality modality,
    String country,
    boolean onlyOpen,
    SearchAlertFrequency frequency,
    Instant createdAt,
    Instant lastCheckedAt) {

  /** Un tope contra el abuso, no una regla de negocio. */
  public static final int MAX_PER_ACCOUNT = 10;

  public static final int TEXT_MAX = 200;

  public SavedJobSearch {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(account, "account");
    Objects.requireNonNull(frequency, "frequency");
    Objects.requireNonNull(createdAt, "createdAt");
    Objects.requireNonNull(lastCheckedAt, "lastCheckedAt");
  }

  /** Una búsqueda nueva, validada; la primera revisión empieza en este instante. */
  public static SavedJobSearch create(
      UUID id,
      AccountId account,
      String text,
      WorkModality modality,
      String country,
      SearchAlertFrequency frequency,
      Instant now) {
    List<FieldViolation> violations = new ArrayList<>();
    String cleanText = text == null || text.isBlank() ? null : text.strip();
    if (cleanText != null && cleanText.length() > TEXT_MAX) {
      violations.add(new FieldViolation("text", "TOO_LONG"));
    }
    if (cleanText != null && cleanText.chars().anyMatch(Character::isISOControl)) {
      violations.add(new FieldViolation("text", "INVALID_CHARACTERS"));
    }
    String cleanCountry =
        country == null || country.isBlank() ? null : country.strip().toUpperCase(Locale.ROOT);
    if (cleanCountry != null && !cleanCountry.matches("[A-Z]{2}")) {
      violations.add(new FieldViolation("country", "INVALID_VALUE"));
    }
    if (frequency == null) {
      violations.add(new FieldViolation("frequency", "REQUIRED"));
    }
    if (cleanText == null && modality == null && cleanCountry == null) {
      violations.add(new FieldViolation("text", "REQUIRED"));
    }
    if (!violations.isEmpty()) {
      throw new ValidationFailedException(violations);
    }
    return new SavedJobSearch(
        id, account, cleanText, modality, cleanCountry, true, frequency, now, now);
  }

  /** Si ya toca revisarla: pasó el intervalo de su frecuencia desde la última revisión. */
  public boolean isDue(Instant now) {
    return !lastCheckedAt.plus(frequency.interval()).isAfter(now);
  }
}
