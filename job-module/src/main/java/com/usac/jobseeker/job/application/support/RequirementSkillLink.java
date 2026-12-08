package com.usac.jobseeker.job.application.support;

import java.util.Objects;
import java.util.UUID;

/**
 * El enlace de un requisito de habilidad a la taxonomía de `cv` (ADR-0019, `tdd/job-module.md`
 * §10.8). Es solo registro: el puntaje sigue comparando por el nombre escrito (TD-038).
 */
public record RequirementSkillLink(UUID skillId, String method, String taxonomyVersion) {

  public RequirementSkillLink {
    Objects.requireNonNull(skillId, "skillId");
    Objects.requireNonNull(method, "method");
    Objects.requireNonNull(taxonomyVersion, "taxonomyVersion");
  }
}
