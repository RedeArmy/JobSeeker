package com.usac.jobseeker.ats.application.usecase.getcompanyhistory;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.ApplicantProfilesPort;
import com.usac.jobseeker.ats.application.support.ApplicationNotesStorePort;
import com.usac.jobseeker.ats.application.support.ApplicationStorePort;
import com.usac.jobseeker.ats.application.support.CompanyPostingsPort;
import com.usac.jobseeker.ats.application.support.ContactableCandidatesPort;
import com.usac.jobseeker.ats.application.support.SavedCandidateStorePort;
import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.SuggestedCandidatePort;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.ApplicationNote;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class GetCompanyHistoryService implements GetCompanyHistoryUseCase {

  private static final String UNKNOWN = "Sin nombre";

  private final Access access;
  private final Targets targets;
  private final Records records;

  public GetCompanyHistoryService(Access access, Targets targets, Records records) {
    this.access = Objects.requireNonNull(access, "access");
    this.targets = Objects.requireNonNull(targets, "targets");
    this.records = Objects.requireNonNull(records, "records");
  }

  /** Quién puede leerlo y dónde queda registrado. */
  public record Access(ActorCapabilityPort capabilities, FeatureFlagsPort flags, AuditPort audit) {}

  /** Cómo se llega al candidato. */
  public record Targets(
      SuggestedCandidatePort suggested,
      SavedCandidateStorePort saved,
      ContactableCandidatesPort contactable) {}

  /** De dónde sale el historial. */
  public record Records(
      CompanyPostingsPort postings,
      ApplicationStorePort applications,
      ApplicationNotesStorePort notes,
      ApplicantProfilesPort names) {}

  @Override
  @Transactional
  public CompanyHistory ofSuggested(
      AccountId recruiter, UUID jobPostingId, UUID candidateProfileId) {
    require(recruiter);
    return of(recruiter, targets.suggested().resolve(recruiter, jobPostingId, candidateProfileId));
  }

  @Override
  @Transactional
  public CompanyHistory ofSaved(AccountId recruiter, UUID savedId) {
    require(recruiter);
    AccountId candidate =
        targets.saved().find(recruiter, savedId).orElseThrow(NotFoundException::new).candidate();
    // Un guardado que hoy está oculto no se puede abrir por su identificador.
    if (!targets.contactable().contactable(recruiter, List.of(candidate)).containsKey(candidate)) {
      throw new NotFoundException();
    }
    return of(recruiter, candidate);
  }

  @Override
  @Transactional
  public CompanyHistory ofApplicant(AccountId recruiter, UUID applicationId) {
    require(recruiter);
    Application application =
        records
            .applications()
            .findById(new ApplicationId(applicationId))
            .filter(a -> !a.candidateAccountId().equals(recruiter))
            .orElseThrow(NotFoundException::new);
    boolean ofTheCompany =
        records.postings().of(recruiter).stream()
            .anyMatch(p -> p.id().equals(application.jobPostingId()));
    if (!ofTheCompany) {
      throw new NotFoundException();
    }
    return of(recruiter, application.candidateAccountId());
  }

  private CompanyHistory of(AccountId recruiter, AccountId candidate) {
    Map<UUID, CompanyPostingsPort.Posting> postings =
        records.postings().of(recruiter).stream()
            .collect(Collectors.toMap(CompanyPostingsPort.Posting::id, Function.identity()));
    List<Application> found =
        postings.isEmpty()
            ? List.of()
            : records.applications().findByCandidateAndJobs(candidate, postings.keySet());
    // Sin procesos y fuera del piloto no hay nada que justifique mostrar su nombre.
    if (found.isEmpty()
        && !access.flags().isEnabledFor(FeatureFlags.TALENT_DISCOVERY_IDENTITY, candidate)) {
      throw new NotFoundException();
    }
    var changes = records.applications().historyOf(found.stream().map(Application::id).toList());
    Map<UUID, List<ApplicationNote>> notes =
        found.stream()
            .collect(
                Collectors.toMap(
                    a -> a.id().value(),
                    a ->
                        records.notes().findByApplication(a.id().value()).stream()
                            .filter(n -> !n.erased())
                            .toList()));
    List<AccountId> people = new ArrayList<>();
    people.add(candidate);
    found.forEach(a -> people.add(postings.get(a.jobPostingId()).owner()));
    notes.values().forEach(list -> list.forEach(n -> people.add(n.author())));
    Map<AccountId, ApplicantProfilesPort.Profile> names =
        records.names().of(people.stream().distinct().toList());
    access
        .audit()
        .append(
            new AuditEntry(
                recruiter,
                "COMPANY_HISTORY_VIEWED",
                "ACCOUNT",
                candidate.value(),
                Map.of("processes", String.valueOf(found.size()))));
    return new CompanyHistory(
        name(names, candidate),
        found.stream()
            .sorted(Comparator.comparing(Application::appliedAt).reversed())
            .map(
                a ->
                    new CompanyHistory.Process(
                        a.id().value(),
                        postings.get(a.jobPostingId()).title(),
                        name(names, postings.get(a.jobPostingId()).owner()),
                        a.status().name(),
                        a.stage().name(),
                        a.rejectionReason() == null ? null : a.rejectionReason().name(),
                        a.appliedAt(),
                        changes.getOrDefault(a.id(), List.of()).stream()
                            .map(
                                c ->
                                    new CompanyHistory.Change(
                                        c.toStatus().name(), c.toStage().name(), c.changedAt()))
                            .toList(),
                        notes.get(a.id().value()).stream()
                            .map(
                                n ->
                                    new CompanyHistory.Note(
                                        name(names, n.author()), n.body(), n.createdAt()))
                            .toList()))
            .toList());
  }

  private static String name(
      Map<AccountId, ApplicantProfilesPort.Profile> names, AccountId account) {
    ApplicantProfilesPort.Profile profile = names.get(account);
    return profile == null ? UNKNOWN : profile.fullName();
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
