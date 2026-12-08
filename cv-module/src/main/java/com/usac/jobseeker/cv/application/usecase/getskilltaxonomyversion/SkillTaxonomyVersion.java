package com.usac.jobseeker.cv.application.usecase.getskilltaxonomyversion;

import java.time.Instant;
import java.util.Objects;

/** La versión de ESCO aplicada en este entorno y cuándo se importó (control D1). */
public record SkillTaxonomyVersion(String version, Instant importedAt) {

  public SkillTaxonomyVersion {
    Objects.requireNonNull(version, "version");
    Objects.requireNonNull(importedAt, "importedAt");
  }
}
