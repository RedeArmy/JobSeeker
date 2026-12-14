package com.usac.jobseeker.cv.application.usecase.getcandidateidentities;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/** Puerto de salida: las identidades de los perfiles descubribles, en lote. */
public interface CandidateIdentityReadPort {

  Map<UUID, CandidateIdentity> discoverable(Collection<UUID> candidateProfileIds);
}
