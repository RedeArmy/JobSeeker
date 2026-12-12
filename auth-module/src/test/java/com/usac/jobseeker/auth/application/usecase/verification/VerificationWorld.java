package com.usac.jobseeker.auth.application.usecase.verification;

import com.usac.jobseeker.auth.application.support.CompanyEmailDomainStorePort;
import com.usac.jobseeker.auth.application.support.InMemoryVerificationBases;
import com.usac.jobseeker.auth.application.support.RecruiterEmailChallengeStorePort;
import com.usac.jobseeker.auth.application.support.RecruiterEndorsementStorePort;
import com.usac.jobseeker.auth.application.usecase.changerecruiterverification.ChangeRecruiterVerificationService;
import com.usac.jobseeker.auth.application.usecase.changerecruiterverification.RecruiterVerificationStorePort;
import com.usac.jobseeker.auth.application.usecase.company.InMemoryCompanies;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverification.RecruiterVerificationReadPort;
import com.usac.jobseeker.auth.domain.model.CompanyMembership;
import com.usac.jobseeker.auth.domain.model.RecruiterEmailChallenge;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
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
import java.util.TreeSet;
import java.util.UUID;

/**
 * El escenario común de las pruebas de la verificación del reclutador: dobles en memoria con la
 * misma semántica condicional que los adaptadores JDBC, y un cambio de verificación real encima,
 * para que cada prueba vea el efecto completo (estado, causa y cascada) y no solo la llamada.
 */
public final class VerificationWorld {

  public static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");

  public final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
  public final Map<AccountId, RecruiterVerification> states = new HashMap<>();
  public final InMemoryVerificationBases bases = new InMemoryVerificationBases();
  public final InMemoryCompanies companies = new InMemoryCompanies();
  public final List<AuditEntry> audits = new ArrayList<>();
  public final List<String> metrics = new ArrayList<>();
  public final List<OutboxEvent> events = new ArrayList<>();
  public final Set<AccountId> operators = new HashSet<>();
  public boolean flagOn = true;

  public final Map<String, UUID> domainOwner = new HashMap<>();
  public final Map<UUID, Set<String>> domains = new HashMap<>();
  public final Map<UUID, RecruiterEmailChallenge> challenges = new HashMap<>();
  public final List<AccountId[]> endorsementRows = new ArrayList<>();
  public int created;

  public final FeatureFlagsPort flags =
      new FeatureFlagsPort() {
        @Override
        public boolean isEnabled(String flag) {
          return flagOn;
        }

        @Override
        public boolean isEnabledFor(String flag, AccountId account) {
          return flagOn;
        }
      };

  public final RecruiterVerificationReadPort read =
      account -> Optional.ofNullable(states.get(account));

  private final RecruiterVerificationStorePort store =
      new RecruiterVerificationStorePort() {
        @Override
        public Optional<RecruiterVerification> findOfRecruiter(AccountId account) {
          return Optional.ofNullable(states.get(account));
        }

        @Override
        public boolean updateIfCurrent(
            AccountId account, RecruiterVerification expected, RecruiterVerification target) {
          if (states.get(account) != expected) {
            return false;
          }
          states.put(account, target);
          return true;
        }
      };

  public final ChangeRecruiterVerificationService change =
      new ChangeRecruiterVerificationService(
          store, bases, (useCase, outcome) -> metrics.add(outcome), clock);

  public final CompanyEmailDomainStorePort domainStore =
      new CompanyEmailDomainStorePort() {
        @Override
        public List<String> domainsOf(UUID companyId) {
          return List.copyOf(new TreeSet<>(domains.getOrDefault(companyId, Set.of())));
        }

        @Override
        public AddResult add(UUID companyId, String domain, Instant now) {
          if (!knownCompanies.contains(companyId)) {
            return AddResult.NO_SUCH_COMPANY;
          }
          UUID owner = domainOwner.get(domain);
          if (owner != null) {
            return owner.equals(companyId) ? AddResult.ALREADY_THERE : AddResult.TAKEN_BY_ANOTHER;
          }
          domainOwner.put(domain, companyId);
          domains.computeIfAbsent(companyId, k -> new HashSet<>()).add(domain);
          return AddResult.ADDED;
        }

        @Override
        public boolean remove(UUID companyId, String domain) {
          if (!companyId.equals(domainOwner.get(domain))) {
            return false;
          }
          domainOwner.remove(domain);
          domains.get(companyId).remove(domain);
          return true;
        }
      };

  public final Set<UUID> knownCompanies = new HashSet<>();

  public final RecruiterEmailChallengeStorePort challengeStore =
      new RecruiterEmailChallengeStorePort() {
        @Override
        public Optional<RecruiterEmailChallenge> findById(UUID id) {
          return Optional.ofNullable(challenges.get(id));
        }

        @Override
        public void replacePending(RecruiterEmailChallenge challenge, Instant now) {
          challenges.replaceAll(
              (id, c) ->
                  c.account().equals(challenge.account()) && c.isPending()
                      ? withStatus(c, RecruiterEmailChallenge.Status.SUPERSEDED)
                      : c);
          challenges.put(challenge.id(), challenge);
          created++;
        }

        @Override
        public long countCreatedSince(AccountId account, Instant since) {
          return challenges.values().stream()
              .filter(c -> c.account().equals(account) && !c.createdAt().isBefore(since))
              .count();
        }

        @Override
        public boolean markSent(UUID id, Instant now) {
          RecruiterEmailChallenge c = challenges.get(id);
          if (c == null || !c.isPending() || c.sentAt() != null) {
            return false;
          }
          challenges.put(
              id,
              new RecruiterEmailChallenge(
                  c.id(),
                  c.account(),
                  c.companyId(),
                  null,
                  c.status(),
                  now,
                  c.createdAt(),
                  c.expiresAt()));
          return true;
        }

        @Override
        public boolean markConfirmed(UUID id) {
          RecruiterEmailChallenge c = challenges.get(id);
          if (c == null || !c.isPending()) {
            return false;
          }
          challenges.put(id, withStatus(c, RecruiterEmailChallenge.Status.CONFIRMED));
          return true;
        }

        @Override
        public int expireDue(Instant now, int limit) {
          int count = 0;
          for (RecruiterEmailChallenge c : List.copyOf(challenges.values())) {
            if (c.isPending() && !c.expiresAt().isAfter(now) && count < limit) {
              challenges.put(c.id(), withStatus(c, RecruiterEmailChallenge.Status.EXPIRED));
              count++;
            }
          }
          return count;
        }
      };

  public final RecruiterEndorsementStorePort endorsementStore =
      new RecruiterEndorsementStorePort() {
        @Override
        public void lockEndorser(AccountId endorser) {
          // Sin concurrencia en la prueba.
        }

        @Override
        public long countActiveGivenBy(AccountId endorser) {
          return endorsementRows.stream().filter(p -> p[0].equals(endorser)).count();
        }

        @Override
        public void activate(AccountId endorser, AccountId endorsed, Instant now) {
          endorsementRows.add(new AccountId[] {endorser, endorsed});
          bases.endorsements.add(new AccountId[] {endorser, endorsed});
        }

        @Override
        public boolean revoke(AccountId endorser, AccountId endorsed, Instant now) {
          boolean removed =
              endorsementRows.removeIf(p -> p[0].equals(endorser) && p[1].equals(endorsed));
          bases.endorsements.removeIf(p -> p[0].equals(endorser) && p[1].equals(endorsed));
          return removed;
        }
      };

  private static RecruiterEmailChallenge withStatus(
      RecruiterEmailChallenge c, RecruiterEmailChallenge.Status status) {
    return new RecruiterEmailChallenge(
        c.id(), c.account(), c.companyId(), null, status, c.sentAt(), c.createdAt(), c.expiresAt());
  }

  /** Una cuenta reclutadora con ese estado. */
  public AccountId recruiter(RecruiterVerification state) {
    AccountId account = new AccountId(UUID.randomUUID());
    states.put(account, state);
    return account;
  }

  /** Una empresa aprobada con esos dominios. */
  public UUID company(String... emailDomains) {
    UUID id = UUID.randomUUID();
    knownCompanies.add(id);
    for (String domain : emailDomains) {
      domainStore.add(id, domain, NOW);
    }
    return id;
  }

  /** La cuenta pertenece, con aprobación, a la empresa. */
  public void join(AccountId account, UUID company) {
    companies.live.put(
        account,
        new CompanyMembership(account, company, "Empresa", CompanyMembership.Status.ACTIVE, NOW));
  }
}
