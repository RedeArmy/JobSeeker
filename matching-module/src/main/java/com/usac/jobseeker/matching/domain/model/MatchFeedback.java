package com.usac.jobseeker.matching.domain.model;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.Objects;

/**
 * Una valoración de un puntaje (REQ-R-13, BR-MATCH-11): útil o no, con la dimensión que quien
 * valora cree que acierta o falla. Guarda el puntaje valorado y su versión. **Nunca** es una
 * etiqueta: es una opinión sesgada por quien la da y solo sirve para elegir qué pares etiquetar
 * (TD-037).
 */
public record MatchFeedback(
    CandidateProfileId profile,
    JobPostingId job,
    Role role,
    AccountId rater,
    Verdict verdict,
    Reason reason,
    double overall,
    boolean calibrated,
    String algorithmVersion,
    Instant at) {

  public MatchFeedback {
    Objects.requireNonNull(profile, "profile");
    Objects.requireNonNull(job, "job");
    Objects.requireNonNull(role, "role");
    Objects.requireNonNull(rater, "rater");
    Objects.requireNonNull(verdict, "verdict");
    Objects.requireNonNull(algorithmVersion, "algorithmVersion");
    Objects.requireNonNull(at, "at");
    // Decir que no es útil sin decir qué falla no ayuda a elegir qué etiquetar.
    if (verdict == Verdict.NOT_USEFUL && reason == null) {
      throw new IllegalArgumentException("una valoración negativa necesita su motivo");
    }
  }

  /** Quién valora. */
  public enum Role {
    RECRUITER,
    CANDIDATE
  }

  /** Si el puntaje le sirvió. */
  public enum Verdict {
    USEFUL,
    NOT_USEFUL
  }

  /** La dimensión del puntaje que acierta o falla, según quien valora. */
  public enum Reason {
    SKILLS,
    EXPERIENCE,
    EDUCATION,
    LOCATION_MODALITY,
    SALARY,
    LANGUAGES,
    OTHER
  }
}
