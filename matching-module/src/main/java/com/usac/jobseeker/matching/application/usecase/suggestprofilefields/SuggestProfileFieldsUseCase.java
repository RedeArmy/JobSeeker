package com.usac.jobseeker.matching.application.usecase.suggestprofilefields;

/** Los campos del perfil más parecidos al texto de una pregunta (BR-APPQ-04). */
public interface SuggestProfileFieldsUseCase {

  /** Nunca falla por el modelo: sin él responde `available = false`. */
  SuggestProfileFieldsResult execute(SuggestProfileFieldsQuery query);
}
