package com.usac.jobseeker.auth.application.usecase.removebackup;

import com.usac.jobseeker.common.domain.model.AccountId;

/** Puerto de entrada: el titular quita su respaldo. */
public interface RemoveBackupUseCase {

  void execute(AccountId owner);
}
