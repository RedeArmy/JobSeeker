package com.usac.jobseeker.ats.infrastructure.adapter.out.auth;

import com.usac.jobseeker.ats.application.support.RecontactNoticePort;
import com.usac.jobseeker.auth.application.usecase.notifyaccount.NotifyAccountUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import org.springframework.stereotype.Component;

/**
 * Los avisos directos de `ats` (invitaciones y solicitudes de información), por el caso de uso de
 * `auth` (ARCH-04).
 */
@Component
public class AuthRecontactNotices implements RecontactNoticePort {

  private final NotifyAccountUseCase notices;

  public AuthRecontactNotices(NotifyAccountUseCase notices) {
    this.notices = notices;
  }

  @Override
  public void notify(AccountId account, String noticeType) {
    notices.execute(account, noticeType);
  }
}
