package com.usac.jobseeker.auth.application.usecase.listmynotices;

import com.usac.jobseeker.auth.application.support.NoticeStorePort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class ListMyNoticesService implements ListMyNoticesUseCase {

  static final int LIMIT = 30;

  private final NoticeStorePort notices;
  private final Clock clock;

  public ListMyNoticesService(NoticeStorePort notices, Clock clock) {
    this.notices = Objects.requireNonNull(notices, "notices");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional(readOnly = true)
  public List<NoticeStorePort.Notice> execute(AccountId account) {
    return notices.latest(account, LIMIT);
  }

  @Override
  @Transactional(readOnly = true)
  public long countUnread(AccountId account) {
    return notices.countUnread(account);
  }

  @Override
  @Transactional
  public void markAllRead(AccountId account) {
    notices.markAllRead(account, clock.instant());
  }
}
