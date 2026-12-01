package com.usac.jobseeker.auth.application.usecase.getproductmetrics;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.LocalDate;
import java.util.List;

public interface MetricsReadPort {

  /** Una cuenta del denominador de adopción y si estuvo activa en su ventana. */
  record Cohort(AccountId account, boolean candidate, boolean recruiter, boolean active) {}

  /**
   * @param account nulo si la cuenta se anonimizó y la respuesta perdió el vínculo
   */
  record Answer(
      AccountId account, boolean asCandidate, boolean asRecruiter, double susScore, int npsScore) {}

  /**
   * @param registeredUpTo último día de registro cuya ventana ya terminó
   */
  List<Cohort> cohort(LocalDate registeredUpTo, int activeFromDay, int activeToDay);

  List<Answer> answers();
}
