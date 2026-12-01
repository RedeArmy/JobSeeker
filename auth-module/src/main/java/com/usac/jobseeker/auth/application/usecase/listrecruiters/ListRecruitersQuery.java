package com.usac.jobseeker.auth.application.usecase.listrecruiters;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import java.util.Objects;

/** Un operador pide las cuentas reclutadoras en un estado de verificación (BR-ACCT-11). */
public record ListRecruitersQuery(
    AccountId operator, RecruiterVerification verification, int page, int size) {

  public static final int MAX_SIZE = 50;
  public static final int MAX_PAGE = 10_000;

  public ListRecruitersQuery {
    Objects.requireNonNull(operator, "operator");
    Objects.requireNonNull(verification, "verification");
  }
}
