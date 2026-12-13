package com.usac.jobseeker.job.application.usecase;

import com.usac.jobseeker.common.application.outbox.DomainEventPublisherPort;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import com.usac.jobseeker.job.application.support.CandidateFactsPort;
import com.usac.jobseeker.job.application.support.CandidateInvitationStorePort;
import com.usac.jobseeker.job.application.support.CapabilityPort;
import com.usac.jobseeker.job.application.support.EligibilityRulesStorePort;
import com.usac.jobseeker.job.application.support.HiddenPostings;
import com.usac.jobseeker.job.application.support.HiddenPostingsPort;
import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.application.support.JobDetailsInput;
import com.usac.jobseeker.job.application.support.JobPostingStorePort;
import com.usac.jobseeker.job.application.support.JobPostingView;
import com.usac.jobseeker.job.application.support.JobRequirementsStorePort;
import com.usac.jobseeker.job.application.support.PublishingGate;
import com.usac.jobseeker.job.application.support.PublishingPolicy;
import com.usac.jobseeker.job.application.usecase.createjobposting.CreateJobPostingCommand;
import com.usac.jobseeker.job.application.usecase.createjobposting.CreateJobPostingService;
import com.usac.jobseeker.job.domain.model.CandidateFacts;
import com.usac.jobseeker.job.domain.model.CandidateInvitation;
import com.usac.jobseeker.job.domain.model.EligibilityRule;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.JobRequirement;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.domain.model.WorkModality;
import com.usac.jobseeker.job.domain.service.EligibilityEvaluator;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Los dobles en memoria que comparten las pruebas de los casos de uso de `job`: un almacén que
 * respeta el *compare-and-set*, capacidades configurables, una bandeja y un contador de métricas
 * que guardan lo que se les entrega, y un reloj que avanza solo cuando la prueba lo pide.
 */
public final class JobFixture {

  public static final Instant START = Instant.parse("2026-11-24T10:00:00Z");

  public final Store store = new Store();
  public final Successions successions = new Successions(store);
  public final InMemoryScheduledTransitions schedules = new InMemoryScheduledTransitions();
  public final com.usac.jobseeker.job.application.support.PostingAccess access =
      new com.usac.jobseeker.job.application.support.PostingAccess(successions, successions);
  public final Capabilities capabilities = new Capabilities();
  public final Map<AccountId, RecruiterVerification> standings = new HashMap<>();
  public final List<OutboxEvent> events = new ArrayList<>();
  public final List<String> metrics = new ArrayList<>();
  public final AccountId owner = new AccountId(UUID.randomUUID());
  public final AccountId stranger = new AccountId(UUID.randomUUID());

  private final AtomicLong tick = new AtomicLong();
  private final Clock clock =
      new Clock() {
        @Override
        public java.time.ZoneId getZone() {
          return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
          return this;
        }

        @Override
        public Instant instant() {
          return START.plusSeconds(tick.get());
        }
      };

  public final JobChange change =
      new JobChange(
          store,
          store,
          capabilities,
          (DomainEventPublisherPort) events::add,
          (useCase, outcome) -> metrics.add(useCase + ":" + outcome),
          UUID::randomUUID,
          new com.usac.jobseeker.job.application.support.PostingAccess(successions, successions));

  /**
   * Por defecto verificadas y con tope alto, para que las pruebas que no son del tope no lo noten.
   */
  public final PublishingPolicy policy = new PublishingPolicy(1, 50);

  public final PublishingGate gate =
      new PublishingGate(
          account -> standings.getOrDefault(account, RecruiterVerification.VERIFIED),
          store,
          policy);

  public JobFixture() {
    capabilities.recruiters.add(owner);
    capabilities.recruiters.add(stranger);
  }

  public Clock clock() {
    return clock;
  }

  /** Avanza el reloj para distinguir el momento de cada cambio. */
  public void advance(long seconds) {
    tick.addAndGet(seconds);
  }

  public static JobDetailsInput input(String title) {
    return new JobDetailsInput(
        title, "Descripción de la vacante", WorkModality.REMOTE, "GT", null, null, null, null);
  }

  /** Crea una vacante en borrador del dueño por el caso de uso real. */
  public JobPostingView draft() {
    return new CreateJobPostingService(
            store, change, clock, UUID::randomUUID, successions, successions)
        .execute(new CreateJobPostingCommand(owner, input("Backend")));
  }

  public List<String> eventTypes() {
    return events.stream().map(OutboxEvent::eventType).toList();
  }

  /** Almacén en memoria de la vacante y sus requisitos, con *compare-and-set* por versión. */
  public static final class Store implements JobPostingStorePort, JobRequirementsStorePort {

    public final Map<JobPostingId, JobPosting> postings = new HashMap<>();
    public final Map<JobPostingId, List<JobRequirement>> requirements = new HashMap<>();

    /** El enlace a la taxonomía que guardó el último reemplazo de cada vacante (ADR-0019). */
    public final Map<
            JobPostingId,
            Map<String, com.usac.jobseeker.job.application.support.RequirementSkillLink>>
        skillLinks = new HashMap<>();

    /** Reglas, datos de candidatos e invitaciones, para el filtro del listado. */
    public final Eligibility eligibility = new Eligibility();

    /** Las cuentas por las que se tomó el candado de recuento, en orden. */
    public final List<AccountId> lockedFor = new ArrayList<>();

    @Override
    public Optional<JobPosting> findById(JobPostingId id) {
      return Optional.ofNullable(postings.get(id)).filter(p -> p.status() != JobStatus.DELETED);
    }

    @Override
    public List<JobPosting> findAllByIdsIncludingDeleted(java.util.Collection<JobPostingId> ids) {
      return ids.stream().map(postings::get).filter(java.util.Objects::nonNull).toList();
    }

    @Override
    public void insert(JobPosting posting) {
      postings.put(posting.id(), posting);
    }

    /** Simula que otra edición se adelantó entre leer y escribir. */
    public boolean loseTheRace;

    @Override
    public long lockAndCountPublished(AccountId owner) {
      lockedFor.add(owner);
      return postings.values().stream()
          .filter(p -> p.isOwnedBy(owner) && p.status() == JobStatus.PUBLISHED)
          .count();
    }

    @Override
    public boolean updateIfVersion(JobPosting posting, long expectedVersion) {
      JobPosting stored = postings.get(posting.id());
      if (loseTheRace || stored == null || stored.version() != expectedVersion) {
        return false;
      }
      postings.put(posting.id(), posting);
      return true;
    }

    @Override
    public List<JobPosting> findOwned(
        AccountId owner, Optional<java.util.UUID> company, long offset, int limit) {
      return owned(owner, company).skip(offset).limit(limit).toList();
    }

    @Override
    public long countOwned(AccountId owner, Optional<java.util.UUID> company) {
      return owned(owner, company).count();
    }

    /** La empresa de cada vacante de empresa; las demás son personales. */
    public final Map<JobPostingId, java.util.UUID> companies = new HashMap<>();

    @Override
    public List<JobPosting> findVisibleToCandidates(
        AccountId excluded, CandidateFacts facts, HiddenPostings hidden, long offset, int limit) {
      return visible(excluded, facts)
          .filter(p -> !isHidden(p.id(), hidden))
          .skip(offset)
          .limit(limit)
          .toList();
    }

    @Override
    public long countVisibleToCandidates(
        AccountId excluded, CandidateFacts facts, HiddenPostings hidden) {
      return visible(excluded, facts).filter(p -> !isHidden(p.id(), hidden)).count();
    }

    /** Lo que `cv` diría que hay que ocultar a cada candidato. */
    public final Map<AccountId, HiddenPostings> hiddenFrom = new HashMap<>();

    public final HiddenPostingsPort hiding =
        candidate -> hiddenFrom.getOrDefault(candidate, HiddenPostings.NONE);

    @Override
    public boolean isHidden(JobPostingId id, HiddenPostings hidden) {
      JobPosting posting = postings.get(id);
      return posting != null
          && (hidden.recruiters().contains(posting.recruiterAccountId())
              || companies.containsKey(id) && hidden.companies().contains(companies.get(id)));
    }

    @Override
    public List<JobPosting> findClosedUntil(Instant cutoff, int limit) {
      return postings.values().stream()
          .filter(p -> p.status() == JobStatus.CLOSED && !p.closedAt().isAfter(cutoff))
          .sorted(java.util.Comparator.comparing(JobPosting::closedAt))
          .limit(limit)
          .toList();
    }

    @Override
    public boolean hasPublished(AccountId owner) {
      return !findPublishedOwnedBy(owner).isEmpty();
    }

    @Override
    public List<JobPosting> findPublishedOwnedBy(AccountId owner) {
      return postings.values().stream()
          .filter(p -> p.isOwnedBy(owner) && p.status() == JobStatus.PUBLISHED)
          .toList();
    }

    private java.util.stream.Stream<JobPosting> owned(
        AccountId owner, Optional<java.util.UUID> company) {
      return postings.values().stream()
          .filter(p -> p.isOwnedBy(owner) && p.status() != JobStatus.DELETED)
          .filter(
              p ->
                  companies.get(p.id()) == null
                      || company.filter(companies.get(p.id())::equals).isPresent())
          .sorted(
              java.util.Comparator.comparing(JobPosting::createdAt)
                  .reversed()
                  .thenComparing(p -> p.id().value()));
    }

    // Lo mismo que el SQL real: publicadas antes que cerradas, de la más reciente a la más vieja.
    // El doble aplica la misma regla que el SQL con el evaluador de dominio (BR-ELIG-04).
    private java.util.stream.Stream<JobPosting> visible(AccountId excluded, CandidateFacts facts) {
      return postings.values().stream()
          .filter(p -> p.status().isVisibleToCandidates() && !p.isOwnedBy(excluded))
          .filter(
              p ->
                  !EligibilityEvaluator.evaluate(
                          eligibility.findByPosting(p.id()),
                          facts,
                          eligibility.isInvited(p.id(), excluded))
                      .hidden())
          .sorted(
              java.util.Comparator.comparing((JobPosting p) -> p.status() == JobStatus.CLOSED)
                  .thenComparing(JobPosting::publishedAt, java.util.Comparator.reverseOrder())
                  .thenComparing(p -> p.id().value()));
    }

    @Override
    public List<JobRequirement> findByPosting(JobPostingId id) {
      return requirements.getOrDefault(id, List.of());
    }

    @Override
    public void replace(
        JobPostingId id,
        List<JobRequirement> items,
        java.util.Map<String, com.usac.jobseeker.job.application.support.RequirementSkillLink>
            links) {
      requirements.put(id, List.copyOf(items));
      skillLinks.put(id, java.util.Map.copyOf(links));
    }
  }

  /** La empresa, el respaldo y los traspasos en memoria, con las condiciones del SQL real. */
  public static final class Successions
      implements com.usac.jobseeker.job.application.support.PostingTransferPort,
          com.usac.jobseeker.job.application.support.SuccessionPort {

    private final Store store;

    Successions(Store store) {
      this.store = store;
      this.companiesByPosting = store.companies;
    }

    public final Map<JobPostingId, java.util.UUID> companiesByPosting;

    @Override
    public Optional<java.util.UUID> companyOf(JobPostingId posting) {
      return Optional.ofNullable(companiesByPosting.get(posting));
    }

    public final Map<AccountId, Plan> plans = new HashMap<>();
    public final Map<AccountId, Standing> standings = new HashMap<>();
    public final Set<AccountId> receivers = new HashSet<>();
    public final List<String> notices = new ArrayList<>();
    private final Map<JobPostingId, AccountId> movedByDeletion = new HashMap<>();

    @Override
    public void tagCompany(JobPostingId posting, java.util.UUID companyId) {
      companiesByPosting.put(posting, companyId);
    }

    @Override
    public int transfer(
        AccountId from,
        AccountId to,
        java.util.UUID companyId,
        Reason reason,
        java.time.Instant now) {
      List<JobPosting> moving =
          store.postings.values().stream()
              .filter(p -> p.isOwnedBy(from) && companyId.equals(companiesByPosting.get(p.id())))
              .filter(p -> p.status().isVisibleToCandidates())
              .toList();
      for (JobPosting p : moving) {
        store.postings.put(p.id(), ownedBy(p, to));
        if (reason == Reason.DELETION) {
          movedByDeletion.put(p.id(), from);
        }
      }
      return moving.size();
    }

    @Override
    public int revertDeletionTransfers(AccountId original, java.time.Instant now) {
      List<JobPostingId> back =
          movedByDeletion.entrySet().stream()
              .filter(e -> e.getValue().equals(original))
              .map(Map.Entry::getKey)
              .toList();
      back.forEach(
          id -> {
            store.postings.put(id, ownedBy(store.postings.get(id), original));
            movedByDeletion.remove(id);
          });
      return back.size();
    }

    @Override
    public List<JobPosting> findPublishedOfCompany(AccountId owner, java.util.UUID companyId) {
      return store.findPublishedOwnedBy(owner).stream()
          .filter(p -> companyId.equals(companiesByPosting.get(p.id())))
          .toList();
    }

    @Override
    public List<CompanyPosting> findCompanyProcesses(int limit) {
      return store.postings.values().stream()
          .filter(p -> companiesByPosting.containsKey(p.id()) && p.status().isVisibleToCandidates())
          .map(p -> new CompanyPosting(p, companiesByPosting.get(p.id())))
          .limit(limit)
          .toList();
    }

    @Override
    public boolean assign(
        JobPostingId posting, AccountId from, AccountId to, java.time.Instant now) {
      JobPosting current = store.postings.get(posting);
      if (current == null || !current.isOwnedBy(from)) {
        return false;
      }
      store.postings.put(posting, ownedBy(current, to));
      return true;
    }

    /**
     * Lo que se devolvería como procesos anteriores; la consulta real se prueba contra Postgres.
     */
    public final List<java.util.UUID> former = new ArrayList<>();

    @Override
    public List<java.util.UUID> findFormerProcesses(
        AccountId account, Optional<java.util.UUID> activeCompany) {
      return former;
    }

    @Override
    public Plan plan(AccountId account) {
      return plans.getOrDefault(account, new Plan(Optional.empty(), Optional.empty()));
    }

    @Override
    public boolean canReceive(AccountId backup, java.util.UUID companyId) {
      return receivers.contains(backup);
    }

    @Override
    public Standing standing(AccountId account) {
      return standings.getOrDefault(account, Standing.ACTIVE);
    }

    @Override
    public void notify(AccountId account, String noticeType) {
      notices.add(noticeType);
    }

    private static JobPosting ownedBy(JobPosting p, AccountId owner) {
      return new JobPosting(
          p.id(),
          owner,
          p.details(),
          p.status(),
          p.acceptingApplications(),
          p.recruitingStage(),
          p.version() + 1,
          p.createdAt(),
          p.updatedAt(),
          p.publishedAt(),
          p.closedAt(),
          p.archivedAt(),
          p.deletedAt());
    }
  }

  /** Las capacidades de cada cuenta, configurables por la prueba. */
  public static final class Capabilities implements CapabilityPort {

    public final Set<AccountId> recruiters = new HashSet<>();
    public final Set<AccountId> candidates = new HashSet<>();

    @Override
    public boolean isRecruiter(AccountId accountId) {
      return recruiters.contains(accountId);
    }

    @Override
    public boolean isCandidate(AccountId accountId) {
      return candidates.contains(accountId);
    }
  }

  /** Reglas por vacante, datos por cuenta e invitaciones vigentes, en memoria. */
  public static final class Eligibility
      implements EligibilityRulesStorePort, CandidateFactsPort, CandidateInvitationStorePort {

    public final Map<JobPostingId, List<EligibilityRule>> rules = new HashMap<>();
    public final Map<AccountId, CandidateFacts> facts = new HashMap<>();
    public final List<CandidateInvitation> invitations = new java.util.ArrayList<>();
    public final java.util.Set<UUID> revoked = new java.util.HashSet<>();

    @Override
    public List<EligibilityRule> findByPosting(JobPostingId id) {
      return rules.getOrDefault(id, List.of());
    }

    @Override
    public void replace(JobPostingId id, List<EligibilityRule> wanted) {
      rules.put(id, List.copyOf(wanted));
    }

    @Override
    public CandidateFacts of(AccountId account) {
      return facts.getOrDefault(account, CandidateFacts.NONE);
    }

    private java.util.stream.Stream<CandidateInvitation> active() {
      return invitations.stream().filter(i -> !revoked.contains(i.id()));
    }

    @Override
    public boolean isInvited(JobPostingId posting, AccountId candidate) {
      return active().anyMatch(i -> i.posting().equals(posting) && i.candidate().equals(candidate));
    }

    /** Una invitación vigente sin pasar por el caso de uso, para probar quien la lee. */
    public void invite(JobPostingId posting, AccountId candidate) {
      invitations.add(
          new CandidateInvitation(
              UUID.randomUUID(),
              posting,
              candidate,
              UUID.randomUUID(),
              new AccountId(UUID.randomUUID()),
              java.time.Instant.EPOCH));
    }

    @Override
    public java.util.Optional<CandidateInvitation> findActive(
        JobPostingId posting, UUID candidateProfileId) {
      return active()
          .filter(
              i -> i.posting().equals(posting) && i.candidateProfileId().equals(candidateProfileId))
          .findFirst();
    }

    @Override
    public boolean insert(CandidateInvitation invitation) {
      if (isInvited(invitation.posting(), invitation.candidate())) {
        return false;
      }
      return invitations.add(invitation);
    }

    @Override
    public boolean revoke(UUID invitationId, java.time.Instant at) {
      return active().anyMatch(i -> i.id().equals(invitationId)) && revoked.add(invitationId);
    }

    @Override
    public List<CandidateInvitation> findActiveByPosting(JobPostingId posting) {
      return active().filter(i -> i.posting().equals(posting)).toList();
    }

    @Override
    public List<CandidateInvitation> findActiveByCandidate(AccountId candidate) {
      return active().filter(i -> i.candidate().equals(candidate)).toList();
    }

    @Override
    public java.util.Set<AccountId> invitedAmong(
        JobPostingId posting, java.util.Collection<AccountId> candidates) {
      return candidates.stream()
          .filter(c -> isInvited(posting, c))
          .collect(java.util.stream.Collectors.toSet());
    }
  }
}
