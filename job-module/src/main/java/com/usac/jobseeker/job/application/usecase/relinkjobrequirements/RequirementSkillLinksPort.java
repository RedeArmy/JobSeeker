package com.usac.jobseeker.job.application.usecase.relinkjobrequirements;

import com.usac.jobseeker.job.application.support.RequirementSkillLink;
import java.util.List;
import java.util.UUID;

/**
 * Lectura por tandas y escritura del enlace de los requisitos de habilidad, sin tocar el nombre.
 */
public interface RequirementSkillLinksPort {

  /** Hasta `limit` requisitos de tipo habilidad con `id` mayor que `after`, ordenados por `id`. */
  List<SkillRequirement> page(UUID after, int limit);

  /**
   * Fija el enlace (nulo lo quita) solo si el nombre sigue siendo el leído y el enlace cambia;
   * devuelve cuántos cambiaron. Repetirlo no escribe nada.
   */
  int relink(List<Relink> rows);

  /** Un requisito tal como se leyó. */
  record SkillRequirement(UUID id, String skillName) {}

  /** El enlace nuevo de un requisito; `link` nulo lo deja sin enlace. */
  record Relink(UUID id, String skillName, RequirementSkillLink link) {}
}
