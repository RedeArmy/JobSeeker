package com.usac.jobseeker.cv.application.usecase.relinkcandidateskills;

/**
 * Vuelve a enlazar las habilidades ya guardadas tras importar la taxonomía (`tdd/cv-module.md`
 * §10.9). Una tanda por llamada y en su propia transacción, para no retener bloqueos.
 */
public interface RelinkCandidateSkillsUseCase {

  RelinkedBatch execute(RelinkCandidateSkillsCommand command);
}
