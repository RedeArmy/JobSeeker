package com.usac.jobseeker.cv.domain.model;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * El escalón 1 del enlace a la taxonomía (ADR-0019, decisión 5): una clave enlaza solo si sus
 * etiquetas enlazables pertenecen a un único concepto vigente y no está bloqueada. El escalón de
 * embeddings no existe todavía (control D3): lo que no resuelve este queda como texto libre.
 */
public final class SkillLinker {

  private SkillLinker() {}

  /**
   * @param concepts los conceptos vigentes con una etiqueta enlazable cuya clave es la del texto
   * @param blocked si la clave está en la lista de las que nunca enlazan
   * @return el concepto, o vacío si no hay ninguno o la clave es ambigua
   */
  public static Optional<UUID> link(Set<UUID> concepts, boolean blocked) {
    // D4: una etiqueta compartida por varios conceptos es ambigua y nunca enlaza sola; elegir uno
    // cambiaría el significado de lo que escribió la persona sin que nadie lo vea.
    if (blocked || concepts.size() != 1) {
      return Optional.empty();
    }
    return Optional.of(concepts.iterator().next());
  }
}
