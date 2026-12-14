package com.usac.jobseeker.cv.application.usecase.discovery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.AlreadyExistsException;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.support.CandidateChange;
import com.usac.jobseeker.cv.application.support.Stamp;
import com.usac.jobseeker.cv.application.usecase.getcontactrestrictions.ContactRestrictionsPort;
import com.usac.jobseeker.cv.application.usecase.getcontactrestrictions.GetContactRestrictionsService;
import com.usac.jobseeker.cv.application.usecase.getcontactrestrictions.RecruiterCompanyPort;
import com.usac.jobseeker.cv.application.usecase.gethiddenrecruiting.CompanyRegistryPort;
import com.usac.jobseeker.cv.application.usecase.gethiddenrecruiting.GetHiddenRecruitingService;
import com.usac.jobseeker.cv.application.usecase.gethiddenrecruiting.HiddenListsPort;
import com.usac.jobseeker.cv.application.usecase.gethiddenrecruiting.HiddenRecruiting;
import com.usac.jobseeker.cv.application.usecase.managecompanyexclusions.CompanyExclusion;
import com.usac.jobseeker.cv.application.usecase.managecompanyexclusions.CompanyExclusionStorePort;
import com.usac.jobseeker.cv.application.usecase.managecompanyexclusions.ManageCompanyExclusionsService;
import com.usac.jobseeker.cv.application.usecase.managerecruiterexclusions.ManageRecruiterExclusionsService;
import com.usac.jobseeker.cv.application.usecase.managerecruiterexclusions.RecruiterExclusion;
import com.usac.jobseeker.cv.application.usecase.managerecruiterexclusions.RecruiterExclusionStorePort;
import com.usac.jobseeker.cv.application.usecase.savecandidateprofile.CandidateProfileStorePort;
import com.usac.jobseeker.cv.domain.model.CandidateDetails;
import com.usac.jobseeker.cv.domain.model.CandidateProfile;
import com.usac.jobseeker.cv.domain.model.CandidateProfileId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Las listas de exclusión y lo que ocultan (ADR-0035 D3, D5, D6, D18, D63). */
class DiscoveryExclusionsUseCasesTest {

  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-12-12T10:00:00Z"), ZoneOffset.UTC);

  private final AccountId account = new AccountId(UUID.randomUUID());
  private final AccountId other = new AccountId(UUID.randomUUID());
  private boolean enabled = true;
  private final FeatureFlagsPort flags =
      new FeatureFlagsPort() {
        @Override
        public boolean isEnabled(String flag) {
          return enabled;
        }

        @Override
        public boolean isEnabledFor(String flag, AccountId of) {
          return enabled;
        }
      };

  // ---- empresas que excluye el candidato ----

  private static final class Companies implements CompanyExclusionStorePort {
    final List<CompanyExclusion> rows = new ArrayList<>();

    @Override
    public List<CompanyExclusion> list(CandidateProfileId profile) {
      return List.copyOf(rows);
    }

    @Override
    public boolean insert(CandidateProfileId profile, CompanyExclusion exclusion, String nameKey) {
      if (rows.stream().anyMatch(r -> r.companyName().equalsIgnoreCase(exclusion.companyName()))) {
        return false;
      }
      return rows.add(exclusion);
    }

    @Override
    public boolean delete(CandidateProfileId profile, UUID id) {
      return rows.removeIf(r -> r.id().equals(id));
    }
  }

  private final Companies companies = new Companies();

  private ManageCompanyExclusionsService companyService() {
    CandidateProfile profile =
        CandidateProfile.create(
            new CandidateProfileId(UUID.randomUUID()),
            account,
            CandidateDetails.of("a@b.co", null, null, null, null, null, null, null, null, null),
            CLOCK.instant());
    CandidateProfileStorePort profiles =
        new CandidateProfileStorePort() {
          @Override
          public Optional<CandidateProfile> findByAccountId(AccountId of) {
            return Optional.of(profile);
          }

          @Override
          public boolean insertIfAbsent(CandidateProfile candidate) {
            return false;
          }

          @Override
          public boolean updateIfVersion(CandidateProfile candidate, long expectedVersion) {
            return false;
          }
        };
    CandidateChange change =
        new CandidateChange(
            profiles,
            id -> null,
            a -> true,
            event -> {},
            (u, o) -> {},
            new Stamp(CLOCK, UUID::randomUUID));
    CompanyRegistryPort registry =
        new CompanyRegistryPort() {
          @Override
          public Set<UUID> companiesNamed(java.util.Collection<String> names) {
            return Set.of();
          }

          @Override
          public Optional<String> keyOf(String name) {
            return Optional.of(name.toLowerCase(java.util.Locale.ROOT));
          }

          @Override
          public Set<AccountId> membersOf(java.util.Collection<UUID> of) {
            return Set.of();
          }
        };
    return new ManageCompanyExclusionsService(companies, change, registry, flags, CLOCK);
  }

  @Test
  void theCompanyListDoesNotExistWhileTheFlagIsOff() {
    enabled = false;
    var service = companyService();

    assertThatThrownBy(() -> service.list(account)).isInstanceOf(NotFoundException.class);
  }

  @Test
  void aCompanyIsStoredAsTypedWithoutExtraSpacesAndCannotRepeatOrGrowForever() {
    var service = companyService();

    assertThat(service.add(account, "  Acme   Talento "))
        .extracting(CompanyExclusion::companyName)
        .containsExactly("Acme Talento");
    assertThatThrownBy(() -> service.add(account, "acme talento"))
        .isInstanceOf(AlreadyExistsException.class);
    assertThatThrownBy(() -> service.add(account, "a"))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> service.add(account, null))
        .isInstanceOf(ValidationFailedException.class);
    for (int i = companies.rows.size(); i < CompanyExclusion.MAX_PER_CANDIDATE; i++) {
      service.add(account, "Empresa " + i);
    }
    assertThatThrownBy(() -> service.add(account, "Una más"))
        .isInstanceOf(ValidationFailedException.class);
  }

  @Test
  void removingWhatIsNotInTheCompanyListIsNotFound() {
    var service = companyService();
    UUID id = service.add(account, "Acme").getFirst().id();

    assertThat(service.remove(account, id)).isEmpty();
    assertThatThrownBy(() -> service.remove(account, id)).isInstanceOf(NotFoundException.class);
  }

  // ---- candidatos que excluye un reclutador ----

  private static final class Candidates implements RecruiterExclusionStorePort {
    final List<RecruiterExclusion> rows = new ArrayList<>();
    AccountId owner;

    @Override
    public List<RecruiterExclusion> list(AccountId recruiter) {
      return List.copyOf(rows);
    }

    @Override
    public int count(AccountId recruiter) {
      return rows.size();
    }

    @Override
    public Optional<AccountId> ownerOf(UUID candidateProfileId) {
      return Optional.ofNullable(owner);
    }

    @Override
    public void insert(AccountId recruiter, RecruiterExclusion exclusion) {
      rows.add(exclusion);
    }

    @Override
    public boolean delete(AccountId recruiter, UUID candidateProfileId) {
      return rows.removeIf(r -> r.candidateProfileId().equals(candidateProfileId));
    }
  }

  private boolean isRecruiter;

  @Test
  void onlyAPilotRecruiterKeepsAListAndNeverExcludesThemselves() {
    var store = new Candidates();
    var service = new ManageRecruiterExclusionsService(store, a -> isRecruiter, flags, CLOCK);
    UUID profile = UUID.randomUUID();

    enabled = false;
    assertThatThrownBy(() -> service.add(account, profile)).isInstanceOf(NotFoundException.class);
    enabled = true;
    assertThatThrownBy(() -> service.add(account, profile))
        .isInstanceOf(ForbiddenCapabilityException.class);
    isRecruiter = true;
    assertThatThrownBy(() -> service.add(account, profile)).isInstanceOf(NotFoundException.class);
    store.owner = account;
    assertThatThrownBy(() -> service.add(account, profile))
        .isInstanceOf(ValidationFailedException.class);
    store.owner = other;
    for (int i = 0; i < RecruiterExclusion.MAX_PER_RECRUITER; i++) {
      store.rows.add(new RecruiterExclusion(UUID.randomUUID(), CLOCK.instant()));
    }
    assertThatThrownBy(() -> service.add(account, profile))
        .isInstanceOf(ValidationFailedException.class);

    store.rows.clear();
    service.add(account, profile);
    assertThat(service.list(account))
        .extracting(RecruiterExclusion::candidateProfileId)
        .containsExactly(profile);
    service.remove(account, profile);
    assertThatThrownBy(() -> service.remove(account, profile))
        .isInstanceOf(NotFoundException.class);
  }

  // ---- lo que se oculta ----

  private Set<UUID> employed = Set.of();
  private List<String> excludedNames = List.of();
  private Set<AccountId> excludedAccounts = Set.of();
  private Set<AccountId> excludedBy = Set.of();
  private Set<UUID> named = Set.of();
  private Set<AccountId> members = Set.of();
  private int registryReads;

  private GetHiddenRecruitingService hiddenService() {
    HiddenListsPort lists =
        new HiddenListsPort() {
          @Override
          public List<String> excludedCompanyNames(AccountId candidate) {
            return excludedNames;
          }

          @Override
          public Set<AccountId> excludedAccounts(AccountId candidate) {
            return excludedAccounts;
          }

          @Override
          public Set<AccountId> recruitersWhoExcluded(AccountId candidate) {
            return excludedBy;
          }
        };
    CompanyRegistryPort registry =
        new CompanyRegistryPort() {
          @Override
          public Set<UUID> companiesNamed(java.util.Collection<String> names) {
            registryReads++;
            return named;
          }

          @Override
          public Optional<String> keyOf(String name) {
            return Optional.of(name);
          }

          @Override
          public Set<AccountId> membersOf(java.util.Collection<UUID> of) {
            registryReads++;
            return members;
          }
        };
    return new GetHiddenRecruitingService(
        lists, registry, accounts -> Map.of(account, employed), flags);
  }

  @Test
  void nothingIsHiddenWhileTheFlagIsOff() {
    enabled = false;
    employed = Set.of(UUID.randomUUID());

    assertThat(hiddenService().execute(account)).isEqualTo(HiddenRecruiting.NONE);
    assertThat(registryReads).isZero();
  }

  @Test
  void theEmployerTheExcludedCompaniesAndBothListsAreHiddenButNeverOneself() {
    UUID employer = UUID.randomUUID();
    UUID excluded = UUID.randomUUID();
    AccountId byMe = new AccountId(UUID.randomUUID());
    AccountId excludedMe = new AccountId(UUID.randomUUID());
    employed = Set.of(employer);
    excludedNames = List.of("Otra");
    named = Set.of(excluded);
    excludedAccounts = Set.of(byMe);
    excludedBy = Set.of(excludedMe);
    members = Set.of(other, account);

    HiddenRecruiting hidden = hiddenService().execute(account);

    assertThat(hidden.companies()).containsExactlyInAnyOrder(employer, excluded);
    assertThat(hidden.recruiters()).containsExactlyInAnyOrder(byMe, excludedMe, other);
  }

  @Test
  void withoutEmployerOrExclusionsTheRegistryIsNotAsked() {
    assertThat(hiddenService().execute(account)).isEqualTo(HiddenRecruiting.NONE);
    assertThat(registryReads).isZero();
  }

  // ---- a quién no puede contactar un reclutador ----

  private GetContactRestrictionsService restrictionsService(
      AccountId byMe, AccountId byCompany, AccountId byAccount, AccountId employee) {
    ContactRestrictionsPort lists =
        new ContactRestrictionsPort() {
          @Override
          public Set<AccountId> whoExcludedCompany(java.util.Collection<String> nameKeys) {
            return nameKeys.contains("acme") ? Set.of(byCompany) : Set.of();
          }

          @Override
          public Set<AccountId> excludedByRecruiter(AccountId recruiter) {
            return Set.of(byMe, recruiter);
          }

          @Override
          public Set<AccountId> whoExcludedAccount(AccountId recruiter) {
            return Set.of(byAccount);
          }

          @Override
          public Set<AccountId> employedAt(UUID companyId, java.time.LocalDate today) {
            return Set.of(employee);
          }
        };
    return new GetContactRestrictionsService(
        lists,
        recruiter ->
            Optional.of(new RecruiterCompanyPort.Company(UUID.randomUUID(), Set.of("acme"))),
        flags,
        CLOCK);
  }

  @Test
  void explicitExclusionsAlwaysRestrictAndEmploymentOnlyWithDiscovery() {
    AccountId byMe = new AccountId(UUID.randomUUID());
    AccountId byCompany = new AccountId(UUID.randomUUID());
    AccountId byAccount = new AccountId(UUID.randomUUID());
    AccountId employee = new AccountId(UUID.randomUUID());
    var service = restrictionsService(byMe, byCompany, byAccount, employee);

    enabled = false;
    assertThat(service.execute(account)).containsExactlyInAnyOrder(byMe, byCompany);
    enabled = true;
    assertThat(service.execute(account))
        .containsExactlyInAnyOrder(byMe, byCompany, byAccount, employee);
  }
}
