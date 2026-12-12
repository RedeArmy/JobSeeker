package com.usac.jobseeker.ats.infrastructure.adapter.out.cv;

import com.usac.jobseeker.ats.application.support.ContactableCandidatesPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.getapplicantprofiles.ApplicantProfile;
import com.usac.jobseeker.cv.application.usecase.getapplicantprofiles.GetApplicantProfilesQuery;
import com.usac.jobseeker.cv.application.usecase.getapplicantprofiles.GetApplicantProfilesUseCase;
import com.usac.jobseeker.cv.application.usecase.getprofilesnapshot.GetProfileSnapshotsQuery;
import com.usac.jobseeker.cv.application.usecase.getprofilesnapshot.GetProfileSnapshotsUseCase;
import com.usac.jobseeker.cv.application.usecase.getprofilesnapshot.ProfileSnapshot;
import com.usac.jobseeker.cv.application.usecase.getvisibleavailability.GetVisibleAvailabilitiesQuery;
import com.usac.jobseeker.cv.application.usecase.getvisibleavailability.GetVisibleAvailabilitiesUseCase;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

  public CvContactableCandidates(
      GetProfileSnapshotsUseCase snapshots,
      GetVisibleAvailabilitiesUseCase availability,
      GetApplicantProfilesUseCase names) {
    this.snapshots = snapshots;
    this.availability = availability;
    this.names = names;
  }

  @Override
  public Map<AccountId, Candidate> contactable(
      AccountId recruiter, Collection<AccountId> accounts) {
    List<AccountId> discoverable =
        snapshots.execute(new GetProfileSnapshotsQuery(List.copyOf(accounts))).stream()
            .filter(ProfileSnapshot::discoverable)
            .map(s -> new AccountId(s.accountId()))
            .toList();
    if (discoverable.isEmpty()) {
      return Map.of();
    }
    Map<AccountId, String> visible =
        availability.execute(new GetVisibleAvailabilitiesQuery(recruiter, discoverable));
    List<AccountId> open =
        discoverable.stream().filter(a -> ACTIVE.equals(visible.get(a))).toList();
    if (open.isEmpty()) {
      return Map.of();
    }
    Map<AccountId, Candidate> result = new LinkedHashMap<>();
    for (ApplicantProfile p : names.execute(new GetApplicantProfilesQuery(open))) {
      result.put(new AccountId(p.accountId()), new Candidate(p.fullName(), p.headline()));
    }
    return result;
  }
}
