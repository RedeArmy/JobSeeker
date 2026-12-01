package com.usac.jobseeker.auth.application.usecase.recordactivity;

import com.usac.jobseeker.auth.domain.model.ActivityCategory;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.LocalDate;

public interface ActivityStorePort {

  /** Repetir la misma fila no cambia nada. */
  void record(AccountId account, LocalDate day, ActivityCategory category);
}
