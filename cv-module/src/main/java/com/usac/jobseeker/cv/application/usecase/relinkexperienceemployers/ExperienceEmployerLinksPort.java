package com.usac.jobseeker.cv.application.usecase.relinkexperienceemployers;

import java.util.List;
import java.util.UUID;

/** Lectura por tandas y escritura del enlace de las experiencias, sin tocar el texto. */
public interface ExperienceEmployerLinksPort {

  /** Hasta `limit` filas con `id` mayor que `after` (o desde el principio), ordenadas por `id`. */
  List<Row> page(UUID after, int limit);

  /**
   * Fija los enlaces solo si el texto sigue siendo el leído y el enlace cambia; devuelve cuántas
   * cambiaron. Así repetirlo no escribe nada (idempotente).
   */
  int relink(List<Link> links);

  /** Una fila tal como se leyó. */
  record Row(UUID id, String company, String clientCompany) {}

  /** El enlace nuevo de una fila; nulo la deja sin enlace. */
  record Link(
      UUID id, String company, String clientCompany, UUID companyId, UUID clientCompanyId) {}
}
