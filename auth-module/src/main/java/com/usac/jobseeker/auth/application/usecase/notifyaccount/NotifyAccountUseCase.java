package com.usac.jobseeker.auth.application.usecase.notifyaccount;

import com.usac.jobseeker.common.domain.model.AccountId;

/**
 * Puerto de entrada interno: otro módulo avisa a una cuenta (BR-ACCT-16). El tipo va como texto
 * porque un módulo no nombra los tipos del dominio de otro (ARCH-04).
 */
public interface NotifyAccountUseCase {

  void execute(AccountId account, String noticeType);
}
