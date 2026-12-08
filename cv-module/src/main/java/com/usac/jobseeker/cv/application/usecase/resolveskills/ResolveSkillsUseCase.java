package com.usac.jobseeker.cv.application.usecase.resolveskills;

import java.util.Map;

/**
 * Enlaza textos de habilidad a la taxonomía (ADR-0019, `tdd/cv-module.md` §10.9). Lo usan `cv` al
 * guardar las habilidades del candidato y `job` al guardar requisitos; ninguno cambia el texto.
 */
public interface ResolveSkillsUseCase {

  /** Por texto, su enlace; un texto sin enlace no aparece en el resultado. */
  Map<String, SkillLink> execute(ResolveSkillsQuery query);
}
