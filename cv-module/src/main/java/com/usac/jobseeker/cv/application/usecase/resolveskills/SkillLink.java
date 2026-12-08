package com.usac.jobseeker.cv.application.usecase.resolveskills;

import java.util.Objects;
import java.util.UUID;

/**
 * El enlace de un texto de habilidad a un concepto de la taxonomía, con el método y la versión con
 * que se hizo (ADR-0019, acción derivada 3). Es un dato aparte del texto, que nunca cambia.
 *
 * @param skillId el concepto (`skills.id`)
 * @param method hoy solo {@link #EXACT_LABEL}
 * @param taxonomyVersion la versión de ESCO importada cuando se enlazó (`v1.2.1`)
 */
public record SkillLink(UUID skillId, String method, String taxonomyVersion) {

  /** Escalón 1: la etiqueta exacta de un único concepto. */
  public static final String EXACT_LABEL = "EXACT_LABEL";

  public SkillLink {
    Objects.requireNonNull(skillId, "skillId");
    Objects.requireNonNull(method, "method");
    Objects.requireNonNull(taxonomyVersion, "taxonomyVersion");
  }
}
