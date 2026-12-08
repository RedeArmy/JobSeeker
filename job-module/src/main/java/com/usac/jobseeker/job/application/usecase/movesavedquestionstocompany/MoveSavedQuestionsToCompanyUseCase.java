package com.usac.jobseeker.job.application.usecase.movesavedquestionstocompany;

/** Al entrar en una empresa, las guardadas personales pasan a ella (BR-APPQ-12). */
public interface MoveSavedQuestionsToCompanyUseCase {

  void execute(MoveSavedQuestionsToCompanyCommand command);
}
