package com.usac.jobseeker.cv.application.usecase.resolveskills;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Lectura de la taxonomía importada, por clave normalizada y en una consulta por lote. */
public interface SkillTaxonomyLookupPort {

  /** La versión de la última importación; vacía si este entorno aún no importó ESCO. */
  Optional<String> currentVersion();

  /**
   * Por clave, los conceptos vigentes que tienen una etiqueta enlazable (no oculta) con esa clave.
   * Una clave sin ninguno no aparece.
   */
  Map<String, Set<UUID>> linkableConcepts(Collection<String> keys);

  /** Las claves de la lista que nunca se enlazan. */
  Set<String> blocked(Collection<String> keys);
}
