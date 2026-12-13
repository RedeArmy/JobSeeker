package com.usac.jobseeker.cv.application.usecase.managerecruiterexclusions;

import java.time.Instant;
import java.util.UUID;

/** Un candidato que un reclutador excluyó, por su perfil opaco (ADR-0035 D6). */
public record RecruiterExclusion(UUID candidateProfileId, Instant createdAt) {

  public static final int MAX_PER_RECRUITER = 500;
}
