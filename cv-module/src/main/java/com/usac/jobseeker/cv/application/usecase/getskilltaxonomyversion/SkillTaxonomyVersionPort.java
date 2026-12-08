package com.usac.jobseeker.cv.application.usecase.getskilltaxonomyversion;

import java.util.Optional;

/** Lectura de la última fila de `skill_taxonomy_imports`. */
public interface SkillTaxonomyVersionPort {

  Optional<SkillTaxonomyVersion> lastImported();
}
