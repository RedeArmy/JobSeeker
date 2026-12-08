package com.usac.jobseeker.cv.domain.model;

/**
 * El tipo de una etiqueta de la taxonomía (ADR-0019). Los tres primeros son los de ESCO; `LOCAL` es
 * una etiqueta que añade JobSeeker, también sobre un concepto de ESCO, y por eso queda marcada como
 * versión modificada (acción derivada 1 del ADR).
 */
public enum SkillLabelKind {
  PREFERRED(true),
  ALTERNATIVE(true),
  // ESCO usa las ocultas para buscar: incluyen casos más concretos («React» bajo «JavaScript
  // Framework») y errores de escritura, así que enlazar por ellas juntaría cosas distintas.
  HIDDEN(false),
  LOCAL(true);

  private final boolean linkable;

  SkillLabelKind(boolean linkable) {
    this.linkable = linkable;
  }

  /** Si una coincidencia exacta con esta etiqueta puede enlazar una habilidad (§10.9). */
  public boolean links() {
    return linkable;
  }
}
