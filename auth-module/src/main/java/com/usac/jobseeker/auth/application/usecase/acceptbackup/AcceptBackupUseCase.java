package com.usac.jobseeker.auth.application.usecase.acceptbackup;

/** Puerto de entrada: aceptar ser respaldo. */
public interface AcceptBackupUseCase {

  void execute(AcceptBackupCommand command);
}
