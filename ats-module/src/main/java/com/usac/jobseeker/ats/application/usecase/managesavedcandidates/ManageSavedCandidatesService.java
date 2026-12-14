package com.usac.jobseeker.ats.application.usecase.managesavedcandidates;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.ApplicationStorePort;
import com.usac.jobseeker.ats.application.support.ContactableCandidatesPort;
import com.usac.jobseeker.ats.application.support.OwnedJobPort;
import com.usac.jobseeker.ats.application.support.SavedCandidateStorePort;
import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.SuggestedCandidatePort;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class ManageSavedCandidatesService implements ManageSavedCandidatesUseCase {

  static final int MAX = 500;

  private final Access access;
  private final Sources sources;
  private final SavedCandidateStorePort store;
  private final Clock clock;

  public ManageSavedCandidatesService(
      Access access, Sources sources, SavedCandidateStorePort store, Clock clock) {
    this.access = Objects.requireNonNull(access, "access");
    this.sources = Objects.requireNonNull(sources, "sources");
    this.store = Objects.requireNonNull(store, "store");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  /** Quién puede usar la lista. */
  public record Access(ActorCapabilityPort capabilities, FeatureFlagsPort flags) {}

  /** De dónde se puede guardar y qué se muestra de cada uno. */
  public record Sources(
      SuggestedCandidatePort suggested,
      ApplicationStorePort applications,
      OwnedJobPort jobs,
      ContactableCandidatesPort contactable) {}

  @Override
  @Transactional
  public UUID saveSuggested(AccountId recruiter, UUID jobPostingId, UUID candidateProfileId) {
    require(recruiter);
    AccountId candidate = sources.suggested().resolve(recruiter, jobPostingId, candidateProfileId);
    // Un sugerido que sigue anónimo para este reclutador no se guarda: la lista muestra nombres.
    if (!access.flags().isEnabledFor(FeatureFlags.TALENT_DISCOVERY_IDENTITY, candidate)) {
      throw new NotFoundException();
    }
    return save(recruiter, candidate);
  }

  @Override
  @Transactional
  public UUID saveApplicant(AccountId recruiter, UUID applicationId) {
    require(recruiter);
    AccountId candidate =
        sources
            .applications()
            .findById(new ApplicationId(applicationId))
            .filter(a -> !a.candidateAccountId().equals(recruiter))
            .filter(a -> sources.jobs().jobStatus(recruiter, a.jobPostingId()).isPresent())
            .orElseThrow(NotFoundException::new)
            .candidateAccountId();
    return save(recruiter, candidate);
  }

  @Override
  @Transactional(readOnly = true)
  public List<SavedCandidate> list(AccountId recruiter) {
    require(recruiter);
    List<SavedCandidateStorePort.Saved> saved = store.list(recruiter);
    if (saved.isEmpty()) {
      return List.of();
    }
    // Con las mismas reglas que impiden contactar: oculto es como no estar.
    Map<AccountId, ContactableCandidatesPort.Candidate> visible =
        sources
            .contactable()
            .contactable(
                recruiter, saved.stream().map(SavedCandidateStorePort.Saved::candidate).toList());
    return saved.stream()
        .filter(s -> visible.containsKey(s.candidate()))
        .map(
            s ->
                new SavedCandidate(
                    s.id(),
                    visible.get(s.candidate()).fullName(),
                    visible.get(s.candidate()).headline(),
                    s.savedAt()))
        .toList();
  }

  @Override
  @Transactional
  public void remove(AccountId recruiter, UUID savedId) {
    require(recruiter);
    if (!store.delete(recruiter, savedId)) {
      throw new NotFoundException();
    }
  }

  private UUID save(AccountId recruiter, AccountId candidate) {
    if (store.count(recruiter) >= MAX) {
      throw new ValidationFailedException(List.of(new FieldViolation("candidate", "TOO_MANY")));
    }
    return store
        .save(
            new SavedCandidateStorePort.Saved(UUID.randomUUID(), candidate, clock.instant()),
            recruiter)
        .id();
  }

  private void require(AccountId recruiter) {
    if (!access.flags().isEnabledFor(FeatureFlags.TALENT_DISCOVERY_IDENTITY, recruiter)) {
      throw new NotFoundException();
    }
    if (!access.capabilities().isRecruiter(recruiter)) {
      throw new ForbiddenCapabilityException();
    }
  }
}
