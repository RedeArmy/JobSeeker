package com.usac.jobseeker.cv.application.usecase.importskilltaxonomy;

/** Carga ESCO y la semilla local en la taxonomía de habilidades (`tdd/cv-module.md` §10.9). */
public interface ImportSkillTaxonomyUseCase {

  ImportedTaxonomy execute(ImportSkillTaxonomyCommand command);
}
