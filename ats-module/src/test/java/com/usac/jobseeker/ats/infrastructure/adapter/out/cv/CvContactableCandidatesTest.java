package com.usac.jobseeker.ats.infrastructure.adapter.out.cv;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.ats.application.support.ContactableCandidatesPort;
import com.usac.jobseeker.ats.application.usecase.getcompanyprocesses.GetCompanyProcessesUseCase;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.getapplicantprofiles.ApplicantProfile;
import com.usac.jobseeker.cv.application.usecase.getcontactrestrictions.GetContactRestrictionsUseCase;
import com.usac.jobseeker.cv.application.usecase.getprofilesnapshot.ProfileSnapshot;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** BR-VIS-11: descubrible y abierto a trabajar para este reclutador; solo nombre y titular. */
class CvContactableCandidatesTest {

  private final AccountId recruiter = new AccountId(UUID.randomUUID());
  private final AccountId open = new AccountId(UUID.randomUUID());
  private final AccountId hidden = new AccountId(UUID.randomUUID());
  private final AccountId notLooking = new AccountId(UUID.randomUUID());

  private boolean discovery;
  private Set<AccountId> restricted = Set.of();
  private Set<AccountId> withColleagues = Set.of();

  private final GetCompanyProcessesUseCase processes =
      new GetCompanyProcessesUseCase() {
        @Override
        public Set<AccountId> inProcessWithColleagues(AccountId of) {
          return withColleagues;
        }

        @Override
        public Set<AccountId> alreadyApplied(AccountId of, UUID posting) {
          return Set.of();
        }

        @Override
        public Set<AccountId> processedBefore(AccountId of, Set<AccountId> among) {
          return Set.of();
        }
      };

  private final FeatureFlagsPort flags =
      new FeatureFlagsPort() {
        @Override
        public boolean isEnabled(String flag) {
          return discovery;
        }

        @Override
        public boolean isEnabledFor(String flag, AccountId of) {
          return discovery;
        }
      };

  private static ProfileSnapshot snapshot(AccountId account, boolean discoverable) {
    return new ProfileSnapshot(
        UUID.randomUUID(),
        account.value(),
        discoverable,
        1,
        1,
        "Backend",
        null,
        null,
        null,
        false,
        null,
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of());
  }

  @Test
  void onlyDiscoverableAndOpenToThisRecruiterAndNeverTheContact() {
    var adapter =
        new CvContactableCandidates(
            query ->
                List.of(snapshot(open, true), snapshot(hidden, false), snapshot(notLooking, true)),
            query ->
                query.candidates().stream()
                    .collect(
                        Collectors.toMap(
                            a -> a, a -> a.equals(open) ? "ACTIVELY_LOOKING" : "UNSET")),
            query ->
                List.of(
                    new ApplicantProfile(
                        open.value(), "Ana", "Backend", "ana@example.test", "123", false)),
            none(),
            processes,
            flags);

    assertThat(adapter.contactable(recruiter, List.of(open, hidden, notLooking)))
        .isEqualTo(Map.of(open, new ContactableCandidatesPort.Candidate("Ana", "Backend")));
  }

  @Test
  void nobodyOpenAsksForNoNames() {
    var none =
        new CvContactableCandidates(
            query -> List.of(snapshot(hidden, false)),
            query -> Map.of(),
            query -> {
              throw new AssertionError("no debe pedir nombres");
            },
            none(),
            processes,
            flags);
    var closed =
        new CvContactableCandidates(
            query -> List.of(snapshot(notLooking, true)),
            query -> Map.of(notLooking, "UNAVAILABLE"),
            query -> {
              throw new AssertionError("no debe pedir nombres");
            },
            none(),
            processes,
            flags);

    assertThat(none.contactable(recruiter, List.of(hidden))).isEmpty();
    assertThat(closed.contactable(recruiter, List.of(notLooking))).isEmpty();
  }

  private GetContactRestrictionsUseCase none() {
    return of -> restricted;
  }

  // ADR-0035 D7 y D8: a quien ya se conoce se le escribe aunque no sea descubrible ni busque, salvo
  // que una exclusión o el proceso de un colega lo impidan.
  @Test
  void withDiscoveryOnlyExclusionsAndColleaguesProcessesRestrict() {
    discovery = true;
    restricted = Set.of(open);
    withColleagues = Set.of(notLooking);
    var adapter =
        new CvContactableCandidates(
            query ->
                List.of(snapshot(open, true), snapshot(hidden, false), snapshot(notLooking, true)),
            query -> {
              throw new AssertionError("la disponibilidad ya no restringe");
            },
            query ->
                query.accounts().stream()
                    .map(
                        a ->
                            new ApplicantProfile(
                                a.value(), "Beto", "QA", "b@example.test", null, false))
                    .toList(),
            none(),
            processes,
            flags);

    assertThat(adapter.contactable(recruiter, List.of(open, hidden, notLooking)))
        .containsOnlyKeys(hidden);
  }
}
