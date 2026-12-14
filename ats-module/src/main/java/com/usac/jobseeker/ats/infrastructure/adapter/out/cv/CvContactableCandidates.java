package com.usac.jobseeker.ats.infrastructure.adapter.out.cv;

import com.usac.jobseeker.ats.application.support.ContactableCandidatesPort;
import com.usac.jobseeker.ats.application.usecase.getcompanyprocesses.GetCompanyProcessesUseCase;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.getapplicantprofiles.ApplicantProfile;
import com.usac.jobseeker.cv.application.usecase.getapplicantprofiles.GetApplicantProfilesQuery;
import com.usac.jobseeker.cv.application.usecase.getapplicantprofiles.GetApplicantProfilesUseCase;
import com.usac.jobseeker.cv.application.usecase.getcontactrestrictions.GetContactRestrictionsUseCase;
import com.usac.jobseeker.cv.application.usecase.getprofilesnapshot.GetProfileSnapshotsQuery;
import com.usac.jobseeker.cv.application.usecase.getprofilesnapshot.GetProfileSnapshotsUseCase;
import com.usac.jobseeker.cv.application.usecase.getvisibleavailability.GetVisibleAvailabilitiesQuery;
import com.usac.jobseeker.cv.application.usecase.getvisibleavailability.GetVisibleAvailabilitiesUseCase;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * BR-VIS-11 con las reglas de `cv`, sin reimplementarlas: perfil legible (candidata activa, no
 * anonimizada), descubrible (BR-DATA-03) y `ACTIVELY_LOOKING` **tal como la ve este reclutador**
 * (la exclusión la convierte en `UNSET`, BR-VIS-06). De `getapplicantprofiles` solo se toman nombre
 * y titular: el contacto no sale de aquí.
 */
@Component
public class CvContactableCandidates implements ContactableCandidatesPort {

  private static final String ACTIVE = "ACTIVELY_LOOKING";

  private final GetProfileSnapshotsUseCase snapshots;
  private final GetVisibleAvailabilitiesUseCase availability;
  private final GetApplicantProfilesUseCase names;
  private final GetContactRestrictionsUseCase restrictions;
  private final GetCompanyProcessesUseCase processes;
  private final FeatureFlagsPort flags;

  public CvContactableCandidates(
      GetProfileSnapshotsUseCase snapshots,
      GetVisibleAvailabilitiesUseCase availability,
      GetApplicantProfilesUseCase names,
      GetContactRestrictionsUseCase restrictions,
      GetCompanyProcessesUseCase processes,
      FeatureFlagsPort flags) {
    this.restrictions = restrictions;
    this.processes = processes;
    this.flags = flags;
    this.snapshots = snapshots;
    this.availability = availability;
    this.names = names;
  }

  @Override
  public Map<AccountId, Candidate> contactable(
      AccountId recruiter, Collection<AccountId> accounts) {
    // ADR-0035 §2: con el descubrimiento, a quien ya se conoce se le puede escribir aunque no sea
    // descubrible ni esté buscando (D7, D8); las exclusiones y los procesos de colegas mandan.
    boolean discovery = flags.isEnabledFor(FeatureFlags.TALENT_DISCOVERY_IDENTITY, recruiter);
    Set<AccountId> restricted = new HashSet<>(restrictions.execute(recruiter));
    restricted.addAll(processes.inProcessWithColleagues(recruiter));
    List<AccountId> readable =
        snapshots.execute(new GetProfileSnapshotsQuery(List.copyOf(accounts))).stream()
            .filter(s -> discovery || s.discoverable())
            .map(s -> new AccountId(s.accountId()))
            .filter(a -> !restricted.contains(a))
            .toList();
    List<AccountId> open = discovery ? readable : activelyLooking(recruiter, readable);
    if (open.isEmpty()) {
      return Map.of();
    }
    Map<AccountId, Candidate> result = new LinkedHashMap<>();
    for (ApplicantProfile p : names.execute(new GetApplicantProfilesQuery(open))) {
      result.put(new AccountId(p.accountId()), new Candidate(p.fullName(), p.headline()));
    }
    return result;
  }

  private List<AccountId> activelyLooking(AccountId recruiter, List<AccountId> discoverable) {
    if (discoverable.isEmpty()) {
      return List.of();
    }
    Map<AccountId, String> visible =
        availability.execute(new GetVisibleAvailabilitiesQuery(recruiter, discoverable));
    return discoverable.stream().filter(a -> ACTIVE.equals(visible.get(a))).toList();
  }
}
