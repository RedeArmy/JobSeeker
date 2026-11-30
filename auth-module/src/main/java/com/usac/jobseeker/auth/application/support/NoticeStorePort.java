package com.usac.jobseeker.auth.application.support;

import com.usac.jobseeker.auth.domain.model.NoticeType;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.List;

/** Puerto de salida de los avisos dentro de la aplicación (BR-ACCT-16). */
public interface NoticeStorePort {

  void add(AccountId account, NoticeType type, Instant at);

  /** Los más recientes primero. */
  List<Notice> latest(AccountId account, int limit);

  long countUnread(AccountId account);

  void markAllRead(AccountId account, Instant at);

  /** Un aviso. */
  record Notice(NoticeType type, Instant createdAt, boolean read) {}
}
