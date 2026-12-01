package com.usac.jobseeker.auth.application.usecase.recordactivity;

/** Anotar que una cuenta hizo hoy una acción con efecto (REQ-P-07). */
public interface RecordActivityUseCase {
  void execute(RecordActivityCommand command);
}
