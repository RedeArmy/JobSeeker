package com.usac.jobseeker.auth.application.usecase.listmynotices;

import com.usac.jobseeker.auth.application.support.NoticeStorePort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;

/** Puerto de entrada: mis avisos, y marcarlos como leídos. */
public interface ListMyNoticesUseCase {

  List<NoticeStorePort.Notice> execute(AccountId account);

  long countUnread(AccountId account);

  void markAllRead(AccountId account);
}
