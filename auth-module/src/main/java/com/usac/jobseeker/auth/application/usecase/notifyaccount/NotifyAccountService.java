package com.usac.jobseeker.auth.application.usecase.notifyaccount;

import com.usac.jobseeker.auth.application.support.NoticeStorePort;
import com.usac.jobseeker.auth.domain.model.NoticeType;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class NotifyAccountService implements NotifyAccountUseCase {

  private final NoticeStorePort notices;
  private final Clock clock;

  public NotifyAccountService(NoticeStorePort notices, Clock clock) {
    this.notices = Objects.requireNonNull(notices, "notices");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  // Se une a la transacción de quien avisa: el aviso queda solo si lo que avisa también queda.
  @Override
  @Transactional
  public void execute(AccountId account, String noticeType) {
    notices.add(account, NoticeType.valueOf(noticeType), clock.instant());
  }
}
