package com.usac.jobseeker.auth.application.usecase.company;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.auth.application.support.CompanyAliasStorePort;
import com.usac.jobseeker.auth.application.support.CompanyAliasStorePort.Alias;
import com.usac.jobseeker.auth.application.usecase.managecompanyaliases.ManageCompanyAliasesCommand;
import com.usac.jobseeker.auth.application.usecase.managecompanyaliases.ManageCompanyAliasesService;
import com.usac.jobseeker.auth.application.usecase.resolvecompany.ResolveCompanyService;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.error.AlreadyExistsException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CompanyAliasesTest {

  private final UUID acme = UUID.randomUUID();
  private final UUID other = UUID.randomUUID();
  private final AccountId operator = new AccountId(UUID.randomUUID());
  private final Map<String, UUID> owners = new HashMap<>();
  private final Map<String, String> display = new HashMap<>();
  private final List<AuditEntry> audits = new ArrayList<>();
  private final List<OutboxEvent> events = new ArrayList<>();
  private final List<String> outcomes = new ArrayList<>();
  private boolean flagOn = true;
  private boolean isOperator = true;

  private final CompanyAliasStorePort store =
      new CompanyAliasStorePort() {
        @Override
        public List<Alias> aliasesOf(UUID companyId) {
          return owners.entrySet().stream()
              .filter(e -> e.getValue().equals(companyId))
              .map(e -> new Alias(e.getKey(), display.get(e.getKey()), e.getKey().equals("acme")))
              .sorted(java.util.Comparator.comparing(Alias::key))
              .toList();
        }

        @Override
        public AddResult add(UUID companyId, String key, String alias, Instant now) {
          if (!companyId.equals(acme) && !companyId.equals(other)) {
            return AddResult.NO_SUCH_COMPANY;
          }
          UUID owner = owners.get(key);
          if (owner != null) {
            return owner.equals(companyId) ? AddResult.ALREADY_THERE : AddResult.TAKEN_BY_ANOTHER;
          }
          owners.put(key, companyId);
          display.put(key, alias);
          return AddResult.ADDED;
        }

        @Override
        public boolean remove(UUID companyId, String key) {
          if (key.equals("acme") || !companyId.equals(owners.get(key))) {
            return false;
          }
          owners.remove(key);
          return true;
        }

        @Override
        public Optional<UUID> companyOf(String key) {
          return Optional.ofNullable(owners.get(key));
        }

        @Override
        public java.util.Set<UUID> companiesOf(java.util.Collection<String> keys) {
          return keys.stream()
              .filter(owners::containsKey)
              .map(owners::get)
              .collect(java.util.stream.Collectors.toSet());
        }
      };

  private ManageCompanyAliasesService manage;

  @BeforeEach
  void setUp() {
    owners.put("acme", acme);
    display.put("acme", "Acme");
    FeatureFlagsPort flags =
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
    manage =
        new ManageCompanyAliasesService(
            account -> isOperator,
            store,
            flags,
            new ManageCompanyAliasesService.Trail(audits::add, events::add),
            (useCase, outcome) -> outcomes.add(outcome),
            Clock.systemUTC(),
            UUID::randomUUID);
  }

  private ManageCompanyAliasesCommand add(UUID company, String alias) {
    return new ManageCompanyAliasesCommand(operator, company, alias, true);
  }

  @Test
  void addingAnAliasStoresItAuditsItAndPublishesTheChange() {
    var names = manage.execute(add(acme, "Acme Guatemala, S.A."));

    assertThat(names).extracting(Alias::key).contains("acme guatemala");
    assertThat(audits)
        .singleElement()
        .satisfies(a -> assertThat(a.action()).isEqualTo("COMPANY_ALIAS_ADDED"));
    assertThat(events)
        .singleElement()
        .satisfies(
            e -> {
              assertThat(e.eventType()).isEqualTo("company.aliases_changed");
              assertThat(e.payload()).contains(acme.toString());
            });
  }

  @Test
  void repeatingTheSameAliasChangesNothingAndLeavesNoTrace() {
    manage.execute(add(acme, "Acme GT"));
    audits.clear();
    events.clear();

    manage.execute(add(acme, "acme gt"));

    assertThat(audits).isEmpty();
    assertThat(events).isEmpty();
    assertThat(outcomes).last().isEqualTo("unchanged");
  }

  @Test
  void anAliasOfAnotherCompanyIsAConflictAndAnUnknownCompanyIsNotFound() {
    manage.execute(add(acme, "Acme GT"));

    var taken = add(other, "Acme GT");
    var unknown = add(UUID.randomUUID(), "Nueva");

    assertThatThrownBy(() -> manage.execute(taken)).isInstanceOf(AlreadyExistsException.class);
    assertThatThrownBy(() -> manage.execute(unknown)).isInstanceOf(NotFoundException.class);
  }

  @Test
  void removingWorksOnceAndNeverRemovesTheOwnName() {
    manage.execute(add(acme, "Acme GT"));
    var remove = new ManageCompanyAliasesCommand(operator, acme, "Acme GT", false);

    assertThat(manage.execute(remove)).extracting(Alias::key).doesNotContain("acme gt");
    assertThatThrownBy(() -> manage.execute(remove)).isInstanceOf(NotFoundException.class);
    var ownName = new ManageCompanyAliasesCommand(operator, acme, "Acme", false);
    assertThatThrownBy(() -> manage.execute(ownName)).isInstanceOf(NotFoundException.class);
  }

  @Test
  void aNonOperatorOrAnOffFlagSeeNothing() {
    var command = add(acme, "Acme GT");
    isOperator = false;
    assertThatThrownBy(() -> manage.execute(command)).isInstanceOf(NotFoundException.class);
    isOperator = true;
    flagOn = false;
    assertThatThrownBy(() -> manage.execute(command)).isInstanceOf(NotFoundException.class);
    assertThat(owners).doesNotContainKey("acme gt");
  }

  @Test
  void anInvalidAliasIsRejected() {
    var blank = add(acme, "  ");

    assertThatThrownBy(() -> manage.execute(blank)).isInstanceOf(ValidationFailedException.class);
  }

  @Test
  void resolvingFindsTheCompanyByExactNormalizedNameAndNeverByPart() {
    var resolve = new ResolveCompanyService(store);
    manage.execute(add(acme, "Acme Guatemala"));

    assertThat(resolve.execute("ACME, S.A.")).contains(acme);
    assertThat(resolve.execute("Acme Guatemala Ltda")).contains(acme);
    assertThat(resolve.execute("Acme Guate")).isEmpty();
    assertThat(resolve.execute("  ")).isEmpty();
    assertThat(resolve.execute(null)).isEmpty();
  }
}
