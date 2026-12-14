package com.usac.jobseeker.cv.application.usecase.getcandidateidentities;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/** Puerto de salida: las identidades de los perfiles descubribles, en lote. */
public interface CandidateIdentityReadPort {

  Map<UUID, Found> discoverable(Collection<UUID> candidateProfileIds);

  /** La identidad y de qué cuenta es, para saber si a esa persona le rige el descubrimiento. */
  record Found(AccountId account, CandidateIdentity identity) {}
}
