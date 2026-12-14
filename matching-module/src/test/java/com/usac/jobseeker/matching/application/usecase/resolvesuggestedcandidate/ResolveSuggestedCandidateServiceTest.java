package com.usac.jobseeker.matching.application.usecase.resolvesuggestedcandidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.SuggestionsDeniedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob.CompanyProcessPort;
import com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob.ContactRestrictions;
import com.usac.jobseeker.matching.domain.model.CandidateProfileId;
import com.usac.jobseeker.matching.domain.model.JobPostingId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Quién hay detrás de un sugerido, y solo para quien lo vio (BR-VIS-12). */
class ResolveSuggestedCandidateServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-03T12:00:00Z");

  private final AccountId recruiter = new AccountId(UUID.randomUUID());
  private final AccountId ana = new AccountId(UUID.randomUUID());
  private final UUID job = UUID.randomUUID();
  private final UUID profile = UUID.randomUUID();
  private final List<Instant> asked = new ArrayList<>();
  private Optional<RecruiterVerification> verification =
      Optional.of(RecruiterVerification.VERIFIED);
  private boolean shown = true;
  private boolean contactable = true;
  private Set<AccountId> restricted = new HashSet<>();
  private final Set<AccountId> withColleagues = new HashSet<>();

  private CompanyProcessPort processes() {
    return new CompanyProcessPort() {
      @Override
      public Set<AccountId> inProcessWithColleagues(AccountId of) {
        return withColleagues;
      }

      @Override
      public Set<AccountId> alreadyApplied(AccountId of, UUID posting) {
        return Set.of();
      }

      @Override
      public Set<AccountId> processedBefore(AccountId asker, Set<AccountId> among) {
        return Set.of();
      }
    };
  }

  private final SuggestionLookupPort lookup =
      new SuggestionLookupPort() {
        @Override
        public boolean shownTo(
            AccountId viewer, JobPostingId j, CandidateProfileId p, Instant since) {
          asked.add(since);
          return shown
              && viewer.equals(recruiter)
              && j.value().equals(job)
              && p.value().equals(profile);
        }

        @Override
        public Optional<AccountId> contactableAccount(CandidateProfileId p) {
          return contactable ? Optional.of(ana) : Optional.empty();
        }
      };
  private final ResolveSuggestedCandidateService service =
      new ResolveSuggestedCandidateService(
          account -> verification,
          lookup,
          new ContactRestrictions(of -> restricted, processes()),
          (u, o) -> {},
          Duration.ofDays(90),
          Clock.fixed(NOW, ZoneOffset.UTC));

  private AccountId resolve(UUID forJob, UUID forProfile) {
    return service.execute(new ResolveSuggestedCandidateQuery(recruiter, forJob, forProfile));
  }

  @Test
  void aProfileShownToThisRecruiterForThisPostingResolvesToItsAccount() {
    assertThat(resolve(job, profile)).isEqualTo(ana);
    assertThat(asked).containsExactly(NOW.minus(Duration.ofDays(90)));
  }

  @Test
  void anotherPostingAnotherProfileOrOneNoLongerDiscoverableAreAllNotFound() {
    UUID otherJob = UUID.randomUUID();
    UUID otherProfile = UUID.randomUUID();
    assertThatThrownBy(() -> resolve(otherJob, profile)).isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> resolve(job, otherProfile)).isInstanceOf(NotFoundException.class);
    contactable = false;
    assertThatThrownBy(() -> resolve(job, profile)).isInstanceOf(NotFoundException.class);
  }

  // ADR-0029: la confianza que pide ver sugeridos es la misma que pide contactarlos.
  @Test
  void anUnverifiedOrSuspendedRecruiterIsDeniedAndANonRecruiterIsForbidden() {
    verification = Optional.of(RecruiterVerification.UNVERIFIED);
    assertThatThrownBy(() -> resolve(job, profile))
        .isInstanceOfSatisfying(
            SuggestionsDeniedException.class,
            e -> assertThat(e.reason()).isEqualTo(SuggestionsDeniedException.Reason.NOT_VERIFIED));
    verification = Optional.of(RecruiterVerification.SUSPENDED);
    assertThatThrownBy(() -> resolve(job, profile))
        .isInstanceOfSatisfying(
            SuggestionsDeniedException.class,
            e -> assertThat(e.reason()).isEqualTo(SuggestionsDeniedException.Reason.SUSPENDED));
    verification = Optional.empty();
    assertThatThrownBy(() -> resolve(job, profile))
        .isInstanceOf(ForbiddenCapabilityException.class);
  }

  // ADR-0035 §2: haberlo visto antes no alcanza, y la respuesta no dice por qué.
  @Test
  void aCandidateLaterExcludedOrInProcessWithAColleagueIsNotFound() {
    restricted = Set.of(ana);
    assertThatThrownBy(() -> resolve(job, profile)).isInstanceOf(NotFoundException.class);

    restricted = Set.of();
    withColleagues.add(ana);
    assertThatThrownBy(() -> resolve(job, profile)).isInstanceOf(NotFoundException.class);
  }
}
