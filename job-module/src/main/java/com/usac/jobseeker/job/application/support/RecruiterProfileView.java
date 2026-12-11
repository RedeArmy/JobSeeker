package com.usac.jobseeker.job.application.support;

import java.util.List;
import java.util.UUID;

/**
 * Lo que se muestra de un reclutador a otra persona (BR-ACCT-08), con el identificador público y
 * sin la cuenta. `verified` dice si una persona de la plataforma revisó al reclutador (REQ-R-10).
 */
public record RecruiterProfileView(
    UUID publicId,
    String fullName,
    String headline,
    String bio,
    String company,
    List<String> specializations,
    List<RecruiterCardPort.Experience> experiences,
    List<RecruiterCardPort.Education> education,
    boolean hasPhoto,
    boolean verified) {

  public RecruiterProfileView {
    specializations = List.copyOf(specializations);
    experiences = List.copyOf(experiences);
    education = List.copyOf(education);
  }

  public static RecruiterProfileView of(RecruiterCardPort.Card card, boolean verified) {
    return new RecruiterProfileView(
        card.publicId(),
        card.fullName(),
        card.headline(),
        card.bio(),
        card.company(),
        card.specializations(),
        card.experiences(),
        card.education(),
        card.hasPhoto(),
        verified);
  }
}
