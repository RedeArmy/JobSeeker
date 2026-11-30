package com.usac.jobseeker.auth.application.usecase.acceptlegaldocuments;

/** Puerto de entrada: registrar la aceptación de los documentos vigentes (TD-052). */
public interface AcceptLegalDocumentsUseCase {

  void execute(AcceptLegalDocumentsCommand command);
}
