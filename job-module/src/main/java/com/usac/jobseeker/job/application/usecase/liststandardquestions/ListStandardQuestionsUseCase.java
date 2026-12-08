package com.usac.jobseeker.job.application.usecase.liststandardquestions;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.StandardQuestion;
import java.util.List;

/** La bolsa estándar que un reclutador puede copiar a sus vacantes (BR-APPQ-10 y 11). */
public interface ListStandardQuestionsUseCase {

  List<StandardQuestion> execute(AccountId recruiter);
}
