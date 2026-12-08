package com.usac.jobseeker.cv.application.usecase.importskilltaxonomy;

import java.util.List;
import java.util.Objects;

/**
 * Importar una versión de ESCO en este entorno (ADR-0019, control D2).
 *
 * @param version la versión que el operador descargó (`v1.2.1`); se registra tal cual
 * @param files las rutas de los zip de clasificación, uno o más idiomas
 */
public record ImportSkillTaxonomyCommand(String version, List<String> files) {

  public ImportSkillTaxonomyCommand {
    Objects.requireNonNull(version, "version");
    files = List.copyOf(Objects.requireNonNull(files, "files"));
  }
}
