package com.usac.jobseeker.ats.application.usecase.companydiscovery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.ApplicantProfilesPort;
import com.usac.jobseeker.ats.application.support.CompanyPostingsPort;
import com.usac.jobseeker.ats.application.support.ContactableCandidatesPort;
import com.usac.jobseeker.ats.application.support.InMemoryApplications;
import com.usac.jobseeker.ats.application.support.InMemoryNotes;
import com.usac.jobseeker.ats.application.support.SavedCandidateStorePort;
import com.usac.jobseeker.ats.application.usecase.erasesavedcandidates.EraseSavedCandidatesService;
import com.usac.jobseeker.ats.application.usecase.getcompanyhistory.CompanyHistory;
import com.usac.jobseeker.ats.application.usecase.getcompanyhistory.GetCompanyHistoryService;
import com.usac.jobseeker.ats.application.usecase.getcompanyprocesses.CompanyProcessStorePort;
import com.usac.jobseeker.ats.application.usecase.getcompanyprocesses.GetCompanyProcessesService;
import com.usac.jobseeker.ats.application.usecase.managesavedcandidates.ManageSavedCandidatesService;
import com.usac.jobseeker.ats.application.usecase.managesavedcandidates.SavedCandidate;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.ApplicationNote;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Guardados, historial y procesos de la empresa (ADR-0035 §5 y §8), con puertos en memoria. */
class CompanyDiscoveryServicesTest {

  private static final Instant NOW = Instant.parse("2026-12-14T10:00:00Z");

  private final AccountId recruiter = new AccountId(UUID.randomUUID());
  private final AccountId colleague = new AccountId(UUID.randomUUID());
  private final AccountId candidate = new AccountId(UUID.randomUUID());
  private final UUID posting = UUID.randomUUID();

  private final Set<AccountId> flagged = new HashSet<>(Set.of(recruiter, candidate));
  private boolean isRecruiter = true;
  private final Set<AccountId> hidden = new HashSet<>();
  private List<CompanyPostingsPort.Posting> company =
      List.of(new CompanyPostingsPort.Posting(posting, "Backend", colleague));

  private final InMemoryApplications applications = new InMemoryApplications();
  private final InMemoryNotes notes = new InMemoryNotes();
  private final List<AuditEntry> audit = new ArrayList<>();
  private final Saved store = new Saved();

  private final FeatureFlagsPort flags =
      new FeatureFlagsPort() {
        @Override
        public boolean isEnabled(String flag) {
          return false;
        }

        @Override
        public boolean isEnabledFor(String flag, AccountId account) {
          return flagged.contains(account);
        }
      };

  private ActorCapabilityPort capabilities() {
    return new ActorCapabilityPort() {
      @Override
      public boolean isCandidate(AccountId accountId) {
        return false;
      }

      @Override
      public boolean isRecruiter(AccountId accountId) {
        return isRecruiter;
      }
    };
  }

  private final ContactableCandidatesPort contactable =
      (of, accounts) -> {
        Map<AccountId, ContactableCandidatesPort.Candidate> found = new LinkedHashMap<>();
        accounts.stream()
            .filter(a -> !hidden.contains(a))
            .forEach(a -> found.put(a, new ContactableCandidatesPort.Candidate("Ana", "Backend")));
        return found;
      };

  private final ManageSavedCandidatesService saved =
      new ManageSavedCandidatesService(
          new ManageSavedCandidatesService.Access(capabilities(), flags),
          new ManageSavedCandidatesService.Sources(
              (of, job, profile) -> candidate,
              applications,
              (of, job) -> job.equals(posting) ? Optional.of("PUBLISHED") : Optional.empty(),
              contactable),
          store,
          Clock.fixed(NOW, ZoneOffset.UTC));

  private final GetCompanyHistoryService history =
      new GetCompanyHistoryService(
          new GetCompanyHistoryService.Access(capabilities(), flags, audit::add),
          new GetCompanyHistoryService.Targets((of, job, profile) -> candidate, store, contactable),
          new GetCompanyHistoryService.Records(
              of -> company,
              applications,
              notes,
              ids ->
                  Map.of(
                      candidate,
                      new ApplicantProfilesPort.Profile("Ana", null, null, null, false))));

  @Test
  void anApplicantIsSavedOnceAndListedWhileNothingHidesThem() {
    Application application = applied(candidate);

    UUID id = saved.saveApplicant(recruiter, application.id().value());

    assertThat(saved.saveApplicant(recruiter, application.id().value())).isEqualTo(id);
    assertThat(saved.list(recruiter))
        .containsExactly(new SavedCandidate(id, "Ana", "Backend", NOW));
    hidden.add(candidate);
    assertThat(saved.list(recruiter)).isEmpty();
    saved.remove(recruiter, id);
    assertThat(saved.list(recruiter)).isEmpty();
    assertThatThrownBy(() -> saved.remove(recruiter, id)).isInstanceOf(NotFoundException.class);
  }

  @Test
  void anAnonymousSuggestionIsNotSaved() {
    flagged.remove(candidate);
    UUID profile = UUID.randomUUID();

    assertThatThrownBy(() -> saved.saveSuggested(recruiter, posting, profile))
        .isInstanceOf(NotFoundException.class);

    flagged.add(candidate);
    assertThat(saved.saveSuggested(recruiter, posting, profile)).isNotNull();
  }

  @Test
  void theListHasACap() {
    store.fill(recruiter, 500);
    UUID profile = UUID.randomUUID();

    assertThatThrownBy(() -> saved.saveSuggested(recruiter, posting, profile))
        .isInstanceOf(ValidationFailedException.class);
  }

  @Test
  void anApplicationForSomeoneElsesPostingCannotBeSaved() {
    Application application = applied(candidate, UUID.randomUUID());
    UUID id = application.id().value();

    assertThatThrownBy(() -> saved.saveApplicant(recruiter, id))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void withoutTheFlagOrTheCapabilityThereIsNoList() {
    UUID anyId = UUID.randomUUID();
    isRecruiter = false;
    assertThatThrownBy(() -> saved.list(recruiter))
        .isInstanceOf(ForbiddenCapabilityException.class);
    assertThatThrownBy(() -> history.ofSaved(recruiter, anyId))
        .isInstanceOf(ForbiddenCapabilityException.class);
    flagged.remove(recruiter);
    assertThatThrownBy(() -> saved.list(recruiter)).isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> history.ofApplicant(recruiter, anyId))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void theHistoryShowsProcessesAndNotesOfTheCompanyAndIsAudited() {
    Application application = applied(candidate);
    notes.insert(note(application, "Buena entrevista", false));
    notes.insert(note(application, "borrada", true));

    CompanyHistory found = history.ofApplicant(recruiter, application.id().value());

    assertThat(found.candidateName()).isEqualTo("Ana");
    assertThat(found.processes()).hasSize(1);
    CompanyHistory.Process process = found.processes().get(0);
    assertThat(process.jobTitle()).isEqualTo("Backend");
    assertThat(process.handledBy()).isEqualTo("Sin nombre");
    assertThat(process.rejectionReason()).isNull();
    assertThat(process.changes())
        .extracting(CompanyHistory.Change::status)
        .containsExactly("ACTIVE");
    assertThat(process.notes())
        .extracting(CompanyHistory.Note::body)
        .containsExactly("Buena entrevista");
    assertThat(audit).extracting(AuditEntry::action).containsExactly("COMPANY_HISTORY_VIEWED");
  }

  @Test
  void anApplicationOutsideTheCompanyIsNotFound() {
    Application application = applied(candidate, UUID.randomUUID());
    UUID id = application.id().value();
    UUID unknown = UUID.randomUUID();

    assertThatThrownBy(() -> history.ofApplicant(recruiter, id))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> history.ofApplicant(recruiter, unknown))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void aSavedCandidateThatIsHiddenCannotBeOpened() {
    UUID id = saved.saveSuggested(recruiter, posting, UUID.randomUUID());
    assertThat(history.ofSaved(recruiter, id).processes()).isEmpty();

    hidden.add(candidate);

    assertThatThrownBy(() -> history.ofSaved(recruiter, id)).isInstanceOf(NotFoundException.class);
  }

  @Test
  void withoutAnyProcessOnlySomeoneWithDiscoveryIsNamed() {
    company = List.of();
    UUID profile = UUID.randomUUID();
    assertThat(history.ofSuggested(recruiter, posting, profile).candidateName()).isEqualTo("Ana");

    flagged.remove(candidate);

    assertThatThrownBy(() -> history.ofSuggested(recruiter, posting, profile))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void companyProcessesRestrictOnlyWithDiscovery() {
    Set<AccountId> people = Set.of(candidate);
    var processes =
        new GetCompanyProcessesService(
            of -> List.of(posting),
            of -> company,
            new CompanyProcessStorePort() {
              @Override
              public Set<AccountId> activeCandidates(Collection<UUID> jobPostingIds) {
                return people;
              }

              @Override
              public Set<AccountId> candidatesOf(UUID jobPostingId) {
                return people;
              }

              @Override
              public Set<AccountId> candidatesAmong(
                  Collection<UUID> jobPostingIds, Set<AccountId> accounts) {
                return people;
              }
            },
            flags);

    assertThat(processes.inProcessWithColleagues(recruiter)).isEqualTo(people);
    assertThat(processes.alreadyApplied(recruiter, posting)).isEqualTo(people);
    assertThat(processes.processedBefore(recruiter, people)).isEqualTo(people);
    assertThat(processes.processedBefore(recruiter, Set.of())).isEmpty();
    company = List.of();
    assertThat(processes.processedBefore(recruiter, people)).isEmpty();
    flagged.remove(recruiter);
    assertThat(processes.inProcessWithColleagues(recruiter)).isEmpty();
    assertThat(processes.alreadyApplied(recruiter, posting)).isEmpty();
    assertThat(processes.processedBefore(recruiter, people)).isEmpty();
  }

  @Test
  void anonymizingErasesTheSavedEntries() {
    saved.saveSuggested(recruiter, posting, UUID.randomUUID());

    new EraseSavedCandidatesService(store).execute(candidate);

    assertThat(saved.list(recruiter)).isEmpty();
  }

  private Application applied(AccountId who) {
    return applied(who, posting);
  }

  private Application applied(AccountId who, UUID job) {
    return applications.put(
        Application.submit(
            new ApplicationId(UUID.randomUUID()),
            UUID.randomUUID(),
            who,
            job,
            UUID.randomUUID(),
            UUID.randomUUID(),
            NOW));
  }

  private ApplicationNote note(Application application, String body, boolean erased) {
    return new ApplicationNote(
        UUID.randomUUID(), application.id().value(), colleague, body, NOW, NOW, erased);
  }

  private static final class Saved implements SavedCandidateStorePort {
    private final Map<AccountId, List<SavedCandidateStorePort.Saved>> rows = new HashMap<>();

    void fill(AccountId recruiter, int count) {
      for (int i = 0; i < count; i++) {
        save(
            new SavedCandidateStorePort.Saved(
                UUID.randomUUID(), new AccountId(UUID.randomUUID()), NOW),
            recruiter);
      }
    }

    @Override
    public SavedCandidateStorePort.Saved save(
        SavedCandidateStorePort.Saved saved, AccountId recruiter) {
      var mine = rows.computeIfAbsent(recruiter, r -> new ArrayList<>());
      var existing = mine.stream().filter(s -> s.candidate().equals(saved.candidate())).findFirst();
      if (existing.isPresent()) {
        return existing.get();
      }
      mine.add(saved);
      return saved;
    }

    @Override
    public int count(AccountId recruiter) {
      return list(recruiter).size();
    }

    @Override
    public List<SavedCandidateStorePort.Saved> list(AccountId recruiter) {
      return List.copyOf(rows.getOrDefault(recruiter, List.of()));
    }

    @Override
    public Optional<SavedCandidateStorePort.Saved> find(AccountId recruiter, UUID id) {
      return list(recruiter).stream().filter(s -> s.id().equals(id)).findFirst();
    }

    @Override
    public boolean delete(AccountId recruiter, UUID id) {
      return rows.getOrDefault(recruiter, new ArrayList<>()).removeIf(s -> s.id().equals(id));
    }

    @Override
    public int eraseOf(AccountId account) {
      rows.values().forEach(list -> list.removeIf(s -> s.candidate().equals(account)));
      return 0;
    }
  }
}
