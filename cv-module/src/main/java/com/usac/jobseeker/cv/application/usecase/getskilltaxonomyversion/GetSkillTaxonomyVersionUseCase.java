package com.usac.jobseeker.cv.application.usecase.getskilltaxonomyversion;

import java.util.Optional;

/**
 * La última importación de la taxonomía, para la página de créditos (ADR-0019, control D1). Vacía
 * si en este entorno aún no se importó ESCO.
 */
public interface GetSkillTaxonomyVersionUseCase {

  Optional<SkillTaxonomyVersion> execute();
}
