package com.usac.jobseeker.auth.application.usecase.listrecruiters;

import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import java.util.List;

/** Las cuentas reclutadoras activas, por estado de verificación. */
public interface RecruiterDirectoryPort {

  /** De la que lleva más tiempo a la más reciente. */
  List<RecruiterSummary> findByVerification(
      RecruiterVerification verification, long offset, int limit);
}
