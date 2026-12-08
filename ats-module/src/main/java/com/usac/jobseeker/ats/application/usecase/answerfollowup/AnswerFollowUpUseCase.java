package com.usac.jobseeker.ats.application.usecase.answerfollowup;

/** Puerto de entrada: el candidato responde una solicitud de información adicional. */
public interface AnswerFollowUpUseCase {

  void execute(AnswerFollowUpCommand command);
}
