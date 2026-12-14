package com.usac.jobseeker.matching.infrastructure.adapter.in.web;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.getcandidateidentities.CandidateIdentity;
import com.usac.jobseeker.cv.application.usecase.getcandidateidentities.GetCandidateIdentitiesUseCase;
import com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob.SuggestedCandidate;
import com.usac.jobseeker.matching.domain.service.PiiRedactor;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Compone la identidad de los sugeridos en el adaptador de entrada (ADR-0035 §1): `matching` no la
 * lee ni la guarda. Con `talent-discovery-identity` apagada para el reclutador no hay ninguna y los
 * sugeridos siguen enmascarados (BR-DISC-16). Solo se le pasan los que se van a mostrar.
 */
@Component
public class SuggestedIdentities {

  private final GetCandidateIdentitiesUseCase identities;
  private final FeatureFlagsPort flags;

  public SuggestedIdentities(GetCandidateIdentitiesUseCase identities, FeatureFlagsPort flags) {
    this.identities = identities;
    this.flags = flags;
  }

  /** Por identificador de perfil; los datos de contacto del texto libre ya van quitados. */
  Map<UUID, CandidateIdentity> of(AccountId recruiter, List<SuggestedCandidate> shown) {
    if (shown.isEmpty() || !flags.isEnabledFor(FeatureFlags.TALENT_DISCOVERY_IDENTITY, recruiter)) {
      return Map.of();
    }
    return identities
        .execute(shown.stream().map(c -> c.profile().value()).toList())
        .entrySet()
        .stream()
        .collect(Collectors.toMap(Map.Entry::getKey, e -> withoutContacts(e.getValue())));
  }

  private static CandidateIdentity withoutContacts(CandidateIdentity identity) {
    return new CandidateIdentity(
        clean(identity.fullName()),
        clean(identity.headline()),
        clean(identity.bio()),
        identity.positions().stream()
            .map(
                p ->
                    new CandidateIdentity.Position(
                        clean(p.title()), clean(p.company()), p.startDate(), p.endDate()))
            .toList(),
        identity.studies().stream()
            .map(
                s ->
                    new CandidateIdentity.Study(
                        clean(s.degree()), clean(s.institution()), s.completionDate()))
            .toList());
  }

  private static String clean(String text) {
    return PiiRedactor.redactContacts(text);
  }
}
