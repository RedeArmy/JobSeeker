package com.usac.jobseeker.cv.application.usecase.getcandidateidentities;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class GetCandidateIdentitiesService implements GetCandidateIdentitiesUseCase {

  private final CandidateIdentityReadPort identities;

  private final FeatureFlagsPort flags;

  public GetCandidateIdentitiesService(
      CandidateIdentityReadPort identities, FeatureFlagsPort flags) {
    this.identities = Objects.requireNonNull(identities, "identities");
    this.flags = Objects.requireNonNull(flags, "flags");
  }

  @Override
  @Transactional(readOnly = true)
  public Map<UUID, CandidateIdentity> execute(Collection<UUID> candidateProfileIds) {
    if (candidateProfileIds.isEmpty()) {
      return Map.of();
    }
    // BR-DISC-01: en `PILOT`, sin la bandera la persona no tiene las protecciones que acompañan a
    // mostrar su nombre (excluir empresas, ocultar vacantes), así que sigue anónima.
    return identities.discoverable(candidateProfileIds).entrySet().stream()
        .filter(
            e -> flags.isEnabledFor(FeatureFlags.TALENT_DISCOVERY_IDENTITY, e.getValue().account()))
        .collect(Collectors.toMap(Map.Entry::getKey, e -> e.getValue().identity()));
  }
}
