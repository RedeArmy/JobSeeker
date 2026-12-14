package com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob;

import com.usac.jobseeker.matching.domain.model.Availability;
import com.usac.jobseeker.matching.domain.model.CandidateCard;
import com.usac.jobseeker.matching.domain.model.CandidateProfileId;
import com.usac.jobseeker.matching.domain.model.CompatibilityScore;
import java.util.Objects;

/**
 * Un candidato sugerido: su identificador opaco, el puntaje con su desglose, la disponibilidad que
 * *este* reclutador puede ver, la tarjeta enmascarada (REQ-C-07) y las reglas que incumple
 * (BR-ELIG-12). No lleva la cuenta, el nombre ni ningún dato de contacto.
 */
public record SuggestedCandidate(
    CandidateProfileId profile,
    CompatibilityScore score,
    Availability availability,
    CandidateCard card,
    SuggestedEligibility eligibility,
    boolean processedByCompany) {

  public SuggestedCandidate {
    Objects.requireNonNull(profile, "profile");
    Objects.requireNonNull(score, "score");
    Objects.requireNonNull(availability, "availability");
    Objects.requireNonNull(card, "card");
    Objects.requireNonNull(eligibility, "eligibility");
  }

  /** Antes de preguntar a `job`: la elegibilidad se añade solo a los que se muestran. */
  public SuggestedCandidate(
      CandidateProfileId profile,
      CompatibilityScore score,
      Availability availability,
      CandidateCard card) {
    this(profile, score, availability, card, SuggestedEligibility.ELIGIBLE, false);
  }

  public SuggestedCandidate withEligibility(SuggestedEligibility checked) {
    return new SuggestedCandidate(profile, score, availability, card, checked, processedByCompany);
  }

  public SuggestedCandidate asProcessedByCompany() {
    return new SuggestedCandidate(profile, score, availability, card, eligibility, true);
  }
}
