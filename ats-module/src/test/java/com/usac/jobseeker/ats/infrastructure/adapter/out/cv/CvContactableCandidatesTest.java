package com.usac.jobseeker.ats.infrastructure.adapter.out.cv;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.ats.application.support.ContactableCandidatesPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.getapplicantprofiles.ApplicantProfile;
import com.usac.jobseeker.cv.application.usecase.getprofilesnapshot.ProfileSnapshot;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** BR-VIS-11: descubrible y abierto a trabajar para este reclutador; solo nombre y titular. */
class CvContactableCandidatesTest {

  private final AccountId recruiter = new AccountId(UUID.randomUUID());
  private final AccountId open = new AccountId(UUID.randomUUID());
  private final AccountId hidden = new AccountId(UUID.randomUUID());
  private final AccountId notLooking = new AccountId(UUID.randomUUID());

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
                        open.value(), "Ana", "Backend", "ana@example.test", "123", false)));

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
            });
    var closed =
        new CvContactableCandidates(
            query -> List.of(snapshot(notLooking, true)),
            query -> Map.of(notLooking, "UNAVAILABLE"),
            query -> {
              throw new AssertionError("no debe pedir nombres");
            });

    assertThat(none.contactable(recruiter, List.of(hidden))).isEmpty();
    assertThat(closed.contactable(recruiter, List.of(notLooking))).isEmpty();
  }
}
