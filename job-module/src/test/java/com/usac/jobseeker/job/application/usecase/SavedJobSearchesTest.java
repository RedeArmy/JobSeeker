package com.usac.jobseeker.job.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.SavedJobSearchStorePort;
import com.usac.jobseeker.job.application.usecase.erasesavedjobsearches.EraseSavedJobSearchesService;
import com.usac.jobseeker.job.application.usecase.listsavedjobsearches.ListSavedJobSearchesService;
import com.usac.jobseeker.job.application.usecase.managesavedjobsearches.ManageSavedJobSearchesCommand;
import com.usac.jobseeker.job.application.usecase.managesavedjobsearches.ManageSavedJobSearchesService;
import com.usac.jobseeker.job.application.usecase.runsavedjobsearchalerts.RunSavedJobSearchAlertsService;
import com.usac.jobseeker.job.application.usecase.runsavedjobsearchalerts.RunSavedJobSearchAlertsUseCase;
import com.usac.jobseeker.job.application.usecase.searchjobpostings.JobSearchStorePort;
import com.usac.jobseeker.job.domain.model.CandidateFacts;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.SavedJobSearch;
import com.usac.jobseeker.job.domain.model.SearchAlertFrequency;
import com.usac.jobseeker.job.domain.model.WorkModality;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * REQ-C-02: guardar búsquedas, avisar una vez por periodo si hay vacantes nuevas y borrar al
 * anonimizar.
 */
class SavedJobSearchesTest {

  private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");

  private final JobFixture f = new JobFixture();
  private final AccountId person = new AccountId(UUID.randomUUID());
  private final Map<UUID, SavedJobSearch> rows = new LinkedHashMap<>();
  private final List<String> metrics = new ArrayList<>();
  private final List<String> notices = new ArrayList<>();
  private boolean candidate = true;
  private boolean flagOn = true;
  private List<JobPostingId> found = List.of();
  private SavedJobSearch lastCriteria;

  private final SavedJobSearchStorePort store =
      new SavedJobSearchStorePort() {
        @Override
        public List<SavedJobSearch> findByAccount(AccountId account) {
          return rows.values().stream().filter(s -> s.account().equals(account)).toList();
        }

        @Override
        public boolean insertIfUnderLimit(SavedJobSearch search, int max) {
          if (findByAccount(search.account()).size() >= max) {
            return false;
          }
          rows.put(search.id(), search);
          return true;
        }

        @Override
        public boolean delete(UUID id, AccountId account) {
          SavedJobSearch s = rows.get(id);
          return s != null && s.account().equals(account) && rows.remove(id) != null;
        }

        @Override
        public List<SavedJobSearch> findDue(Instant now, int limit) {
          return rows.values().stream()
              .filter(s -> s.isDue(now))
              .sorted(Comparator.comparing(SavedJobSearch::lastCheckedAt))
              .limit(limit)
              .toList();
        }

        @Override
        public void markChecked(UUID id, Instant now) {
          SavedJobSearch s = rows.get(id);
          rows.put(
              id,
              new SavedJobSearch(
                  s.id(),
                  s.account(),
                  s.text(),
                  s.modality(),
                  s.country(),
                  s.onlyOpen(),
                  s.frequency(),
                  s.createdAt(),
                  now));
        }

        @Override
        public int eraseOf(AccountId account) {
          int before = rows.size();
          rows.values().removeIf(s -> s.account().equals(account));
          return before - rows.size();
        }
      };

  private final com.usac.jobseeker.job.application.support.CapabilityPort capabilities =
      new com.usac.jobseeker.job.application.support.CapabilityPort() {
        @Override
        public boolean isRecruiter(AccountId accountId) {
          return false;
        }

        @Override
        public boolean isCandidate(AccountId accountId) {
          return candidate;
        }
      };

  private final FeatureFlagsPort flags =
      new FeatureFlagsPort() {
        @Override
        public boolean isEnabled(String flag) {
          return flagOn;
        }

        @Override
        public boolean isEnabledFor(String flag, AccountId account) {
          return flagOn && FeatureFlags.SAVED_SEARCH_ALERTS.equals(flag);
        }
      };

  private final ManageSavedJobSearchesService manage =
      new ManageSavedJobSearchesService(
          capabilities,
          store,
          flags,
          (u, o) -> metrics.add(o),
          UUID::randomUUID,
          Clock.fixed(NOW, ZoneOffset.UTC));
  private final ListSavedJobSearchesService list =
      new ListSavedJobSearchesService(capabilities, store, flags);

  private final JobSearchStorePort search =
      (criteria, semantic, facts) -> new JobSearchStorePort.Hits(found, found.size());

  private RunSavedJobSearchAlertsService runner(Instant at) {
    return new RunSavedJobSearchAlertsService(
        store,
        search,
        f.store,
        new RunSavedJobSearchAlertsService.Effects(
            capabilities,
            flags,
            account -> CandidateFacts.NONE,
            (account, type) -> notices.add(type + ":" + account.value()),
            (u, o) -> metrics.add(o)),
        Clock.fixed(at, ZoneOffset.UTC),
        50);
  }

  private List<SavedJobSearch> add(String text, SearchAlertFrequency frequency) {
    return manage.execute(
        new ManageSavedJobSearchesCommand.Add(person, text, null, null, frequency));
  }

  /** Una vacante publicada en el instante dado, ya guardada en el almacén de pruebas. */
  private JobPostingId publishedAt(Instant when) {
    JobPosting posting = JobStates.published(f).posting();
    JobPosting stamped =
        new JobPosting(
            posting.id(),
            posting.recruiterAccountId(),
            posting.details(),
            posting.status(),
            posting.acceptingApplications(),
            posting.recruitingStage(),
            posting.version(),
            posting.createdAt(),
            when,
            when,
            posting.closedAt(),
            posting.archivedAt(),
            posting.deletedAt());
    f.store.postings.put(stamped.id(), stamped);
    return stamped.id();
  }

  @Test
  void savingKeepsTheCriteriaCleanAndNeedsAtLeastOne() {
    var saved =
        manage.execute(
            new ManageSavedJobSearchesCommand.Add(
                person,
                "  backend java ",
                WorkModality.REMOTE,
                " gt ",
                SearchAlertFrequency.WEEKLY));

    assertThat(saved)
        .singleElement()
        .satisfies(
            s -> {
              assertThat(s.text()).isEqualTo("backend java");
              assertThat(s.country()).isEqualTo("GT");
              assertThat(s.lastCheckedAt()).isEqualTo(NOW);
            });
    for (var bad :
        List.of(
            new ManageSavedJobSearchesCommand.Add(
                person, "  ", null, null, SearchAlertFrequency.DAILY),
            new ManageSavedJobSearchesCommand.Add(
                person, "x".repeat(201), null, null, SearchAlertFrequency.DAILY),
            new ManageSavedJobSearchesCommand.Add(
                person, "a\u0000b", null, null, SearchAlertFrequency.DAILY),
            new ManageSavedJobSearchesCommand.Add(
                person, null, null, "GTM", SearchAlertFrequency.DAILY),
            new ManageSavedJobSearchesCommand.Add(
                person, null, null, "  ", SearchAlertFrequency.DAILY),
            new ManageSavedJobSearchesCommand.Add(person, "x", null, null, null))) {
      assertThatThrownBy(() -> manage.execute(bad)).isInstanceOf(ValidationFailedException.class);
    }
    assertThat(rows).hasSize(1);
  }

  @Test
  void anAccountHoldsAtMostTenSearchesAndCanRemoveOnlyItsOwn() {
    for (int i = 0; i < SavedJobSearch.MAX_PER_ACCOUNT; i++) {
      add("busqueda " + i, SearchAlertFrequency.DAILY);
    }

    assertThatThrownBy(() -> add("una más", SearchAlertFrequency.DAILY))
        .isInstanceOf(ValidationFailedException.class);
    UUID id = rows.keySet().iterator().next();
    assertThatThrownBy(
            () ->
                manage.execute(
                    new ManageSavedJobSearchesCommand.Remove(new AccountId(UUID.randomUUID()), id)))
        .isInstanceOf(NotFoundException.class);
    assertThat(manage.execute(new ManageSavedJobSearchesCommand.Remove(person, id))).hasSize(9);
    assertThat(metrics).contains("limit", "not_found", "remove");
  }

  @Test
  void aNonCandidateIsForbiddenAndAnOffFlagMakesItNotExist() {
    candidate = false;
    assertThatThrownBy(() -> add("x", SearchAlertFrequency.DAILY))
        .isInstanceOf(ForbiddenCapabilityException.class);
    assertThatThrownBy(() -> list.execute(person)).isInstanceOf(ForbiddenCapabilityException.class);
    candidate = true;
    flagOn = false;
    assertThatThrownBy(() -> add("x", SearchAlertFrequency.DAILY))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> list.execute(person)).isInstanceOf(NotFoundException.class);
    assertThat(metrics).contains("forbidden", "disabled");
  }

  @Test
  void anAlertNoticesOnlyPostingsPublishedAfterTheLastCheckAndSendsOneNotice() {
    add("backend", SearchAlertFrequency.DAILY);
    var oldOne = publishedAt(NOW.minusSeconds(3600));
    var fresh = publishedAt(NOW.plusSeconds(3600));
    found = List.of(oldOne, fresh);
    Instant nextDay = NOW.plusSeconds(86_400 + 7200);

    var first = runner(nextDay).execute();
    var again = runner(nextDay).execute();

    assertThat(first.checked()).isOne();
    assertThat(first.notified()).isOne();
    assertThat(notices).containsExactly("SAVED_SEARCH_DIGEST:" + person.value());
    assertThat(again.checked()).as("ya se revisó: no toca hasta el siguiente periodo").isZero();
    assertThat(rows.values())
        .singleElement()
        .extracting(SavedJobSearch::lastCheckedAt)
        .isEqualTo(nextDay);
  }

  @Test
  void withoutNewPostingsNobodyIsNoticedButTheCheckAdvances() {
    add("backend", SearchAlertFrequency.DAILY);
    found = List.of(publishedAt(NOW.minusSeconds(60)));
    Instant nextDay = NOW.plusSeconds(86_400 + 1);

    var result = runner(nextDay).execute();

    assertThat(result.notified()).isZero();
    assertThat(notices).isEmpty();
    assertThat(rows.values())
        .singleElement()
        .extracting(SavedJobSearch::lastCheckedAt)
        .isEqualTo(nextDay);
    assertThat(metrics).endsWith("nothing");
  }

  @Test
  void aWeeklySearchWaitsAWeekAndOnesOfAccountsWithoutTheFlagOrTheCapabilityAreSkipped() {
    add("semanal", SearchAlertFrequency.WEEKLY);
    found = List.of(publishedAt(NOW.plusSeconds(10)));

    assertThat(runner(NOW.plusSeconds(86_400 * 3L)).execute().checked()).isZero();
    flagOn = false;
    assertThat(runner(NOW.plusSeconds(86_400 * 8L)).execute())
        .isEqualTo(new RunSavedJobSearchAlertsUseCase.Result(0, 0, 1));
    flagOn = true;
    candidate = false;
    assertThat(runner(NOW.plusSeconds(86_400 * 8L)).execute().skipped()).isOne();
    candidate = true;
    assertThat(runner(NOW.plusSeconds(86_400 * 8L)).execute().notified()).isOne();
  }

  @Test
  void aPostingWithoutAPublicationDateNeverTriggersAnAlert() {
    add("backend", SearchAlertFrequency.DAILY);
    JobPostingId draft = f.draft().posting().id();
    found = List.of(draft, new JobPostingId(UUID.randomUUID()));

    assertThat(runner(NOW.plusSeconds(86_400 * 2L)).execute().notified()).isZero();
    assertThat(SearchAlertFrequency.WEEKLY.interval().toDays()).isEqualTo(7);
  }

  @Test
  void aBatchSizeThatIsNotPositiveIsRejected() {
    assertThatThrownBy(
            () ->
                new RunSavedJobSearchAlertsService(
                    store,
                    search,
                    f.store,
                    new RunSavedJobSearchAlertsService.Effects(
                        capabilities, flags, a -> CandidateFacts.NONE, (a, t) -> {}, (u, o) -> {}),
                    Clock.fixed(NOW, ZoneOffset.UTC),
                    0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void erasingDeletesOnlyThatAccountsSearchesAndIsIdempotent() {
    add("mía", SearchAlertFrequency.DAILY);
    var other = new AccountId(UUID.randomUUID());
    manage.execute(
        new ManageSavedJobSearchesCommand.Add(
            other, "ajena", null, null, SearchAlertFrequency.DAILY));
    var erase = new EraseSavedJobSearchesService(store, (u, o) -> metrics.add(o));

    erase.execute(person);
    erase.execute(person);

    assertThat(rows.values()).singleElement().extracting(SavedJobSearch::account).isEqualTo(other);
    assertThat(metrics).endsWith("erased", "nothing");
  }

  @Test
  void listingDoesNotNeedTheFlagToBeOffWhenTheAccountIsACandidate() {
    add("visible", SearchAlertFrequency.DAILY);

    assertThat(list.execute(person)).hasSize(1);
  }
}
