package com.usac.jobseeker.job.application.usecase.managestandardquestions;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.StandardQuestion;

/**
 * Los operadores mantienen la bolsa estándar (BR-APPQ-10): la amplían, corrigen y retiran. Nunca se
 * borra una pregunta, porque las vacantes que la copiaron recuerdan su origen.
 */
public interface ManageStandardQuestionsUseCase {

  /** Todas, también las retiradas. */
  StandardQuestionBank list(AccountId operator);

  StandardQuestion create(CreateStandardQuestionCommand command);

  StandardQuestion update(UpdateStandardQuestionCommand command);

  StandardQuestion retire(StandardQuestionStatusCommand command);

  StandardQuestion restore(StandardQuestionStatusCommand command);
}
