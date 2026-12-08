package com.usac.jobseeker.cv.application.usecase.importskilltaxonomy;

import com.usac.jobseeker.cv.domain.model.SkillTaxonomy;
import java.util.Optional;
import java.util.Set;

/** Escritura de la taxonomía, entera y dentro de la transacción del caso de uso. */
public interface SkillTaxonomyStorePort {

  /** Versión, hashes de los archivos y hash de la semilla de la última importación aplicada. */
  Optional<Fingerprint> lastImport();

  /**
   * Deja la taxonomía igual a la dada: conceptos nuevos o actualizados, los que ya no vienen como
   * `OBSOLETE` (nunca se borran), etiquetas y lista de bloqueo reemplazadas, y la fila de la
   * importación.
   */
  void replace(SkillTaxonomy taxonomy, TaxonomyImport imported);

  /** Lo que identifica una importación para no repetirla. */
  record Fingerprint(String version, Set<String> fileHashes, String localSeedSha256) {}
}
