package com.usac.jobseeker.job.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;

/** Puerto de salida hacia `cv`, que conoce el empleo declarado y las listas de exclusión. */
public interface HiddenPostingsPort {

  HiddenPostings of(AccountId candidate);
}
