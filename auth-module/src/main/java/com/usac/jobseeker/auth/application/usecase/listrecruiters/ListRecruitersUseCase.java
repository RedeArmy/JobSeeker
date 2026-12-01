package com.usac.jobseeker.auth.application.usecase.listrecruiters;

/** La cola de verificación que atiende un operador (BR-ACCT-11, ADR-0029). */
public interface ListRecruitersUseCase {
  RecruiterPage execute(ListRecruitersQuery query);
}
