package com.usac.jobseeker.cv.application.usecase.managecompanyexclusions;

import java.time.Instant;
import java.util.UUID;

/** Una empresa que el candidato excluyó, tal como la escribió (ADR-0035 D5). */
public record CompanyExclusion(UUID id, String companyName, Instant createdAt) {

  /** Acota el abuso y el costo de resolver los nombres en cada listado. */
  public static final int MAX_PER_CANDIDATE = 50;

  public static final int MAX_NAME = 120;
}
