package com.usac.jobseeker.cv.application.usecase.saverecruiterprofile;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.domain.model.RecruiterProfile;
import java.util.Optional;

/** Puerto de salida de `recruiter_profiles` (data-model.md §4.5). */
public interface RecruiterProfileStorePort {

  Optional<RecruiterProfile> findByAccount(AccountId account);

  /** Crea la fila; `false` si otra petición la creó antes (una por cuenta). */
  boolean insert(RecruiterProfile profile);

  /** Escribe con *compare-and-set* sobre la versión; `false` si otra edición se adelantó. */
  boolean updateIfVersion(RecruiterProfile profile, long expectedVersion);
}
