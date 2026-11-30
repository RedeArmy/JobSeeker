package com.usac.jobseeker.auth.application.usecase.configurebackup;

/** Puerto de entrada: designar un respaldo, que queda pendiente de que acepte. */
public interface ConfigureBackupUseCase {

  void execute(ConfigureBackupCommand command);
}
