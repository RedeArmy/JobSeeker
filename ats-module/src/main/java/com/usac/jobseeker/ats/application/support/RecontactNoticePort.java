package com.usac.jobseeker.ats.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;

/** Un aviso dentro de la aplicación, por su código (BR-ACCT-16). */
public interface RecontactNoticePort {

  void notify(AccountId account, String noticeType);
}
