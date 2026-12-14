package com.usac.jobseeker.cv.application.usecase.getcandidateidentities;

import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class GetCandidateIdentitiesService implements GetCandidateIdentitiesUseCase {

  private final CandidateIdentityReadPort identities;

  public GetCandidateIdentitiesService(CandidateIdentityReadPort identities) {
    this.identities = Objects.requireNonNull(identities, "identities");
  }

  @Override
  @Transactional(readOnly = true)
  public Map<UUID, CandidateIdentity> execute(Collection<UUID> candidateProfileIds) {
    return candidateProfileIds.isEmpty() ? Map.of() : identities.discoverable(candidateProfileIds);
  }
}
