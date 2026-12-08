package com.usac.jobseeker.cv.domain.event;

import java.util.UUID;

/**
 * Se aplicó una versión de la taxonomía de habilidades (ADR-0019, `tdd/cv-module.md` §10.9). `cv` y
 * `job` re-enlazan lo que ya tenían guardado; ninguno recalcula puntajes, porque el puntaje todavía
 * compara por texto (TD-038). El agregado es la fila de la importación.
 *
 * <p>Solo lleva el identificador y la versión: nada de ninguna persona.
 */
public final class SkillTaxonomyImported {

  public static final String EVENT_TYPE = "skills.taxonomy_imported";
  public static final String AGGREGATE_TYPE = "skill_taxonomy";

  private SkillTaxonomyImported() {}

  /** La versión ya se validó contra `v\d+.\d+(.\d+)?`: no hay nada que escapar. */
  public static String payload(UUID importId, String version) {
    return "{\"importId\":\"" + importId + "\",\"version\":\"" + version + "\"}";
  }
}
