package com.usac.jobseeker.job.application.usecase.managesavedquestions;

import com.usac.jobseeker.job.domain.model.SavedQuestion;

/**
 * Guardar, corregir y quitar preguntas de la bolsa que hoy ve el reclutador (BR-APPQ-12). Todo
 * miembro activo de una empresa cambia las de su empresa: ADR-0024 no tiene roles.
 */
public interface ManageSavedQuestionsUseCase {

  SavedQuestion save(SaveQuestionCommand command);

  SavedQuestion update(UpdateSavedQuestionCommand command);

  void remove(RemoveSavedQuestionCommand command);
}
