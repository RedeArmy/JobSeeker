package com.usac.jobseeker.auth.application.usecase.confirmrecruiteremailverification;

/** Confirma el correo corporativo y verifica la cuenta como de su empresa (ADR-0029 enm. 1). */
public interface ConfirmRecruiterEmailVerificationUseCase {

  /**
   * @return `true` si la cuenta quedó verificada ahora; `false` si ya lo estaba
   * @throws com.usac.jobseeker.common.domain.error.NotFoundException por **cualquier** motivo de
   *     rechazo —ficha inválida, de otra cuenta, vencida, ya usada o reemplazada, o una cuenta que
   *     ya no puede verificarse—, sin decir cuál
   */
  boolean execute(ConfirmRecruiterEmailVerificationCommand command);
}
