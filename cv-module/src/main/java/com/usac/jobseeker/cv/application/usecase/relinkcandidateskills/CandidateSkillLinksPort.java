package com.usac.jobseeker.cv.application.usecase.relinkcandidateskills;

import com.usac.jobseeker.cv.application.usecase.resolveskills.SkillLink;
import java.util.List;
import java.util.UUID;

/** Lectura por tandas y escritura del enlace de `candidate_skills`, sin tocar el texto. */
public interface CandidateSkillLinksPort {

  /** Hasta `limit` filas con `id` mayor que `after` (o desde el principio), ordenadas por `id`. */
  List<SkillRow> page(UUID after, int limit);

  /**
   * Fija el enlace de cada fila (nulo la desenlaza) solo si su nombre sigue siendo el leído y el
   * enlace cambia; devuelve cuántas cambiaron. Así repetirlo no escribe nada (idempotente).
   */
  int relink(List<Relink> rows);

  /** Una fila tal como se leyó. */
  record SkillRow(UUID id, String rawName) {}

  /** El enlace nuevo de una fila; `link` nulo la deja sin enlace. */
  record Relink(UUID id, String rawName, SkillLink link) {}
}
