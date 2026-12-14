package com.usac.jobseeker.cv.infrastructure.adapter.out.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.application.usecase.getrecruitercompany.GetRecruiterCompanyUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuthCompanyAdaptersTest {

  private final AccountId recruiter = new AccountId(UUID.randomUUID());
  private final UUID company = UUID.randomUUID();

  @Test
  void theRegistryDelegatesToAuth() {
    var registry =
        new AuthCompanyRegistry(
            new com.usac.jobseeker.auth.application.usecase.resolvecompany.ResolveCompanyUseCase() {
              @Override
              public Optional<UUID> execute(String name) {
                return Optional.empty();
              }

              @Override
              public Set<UUID> executeAll(Collection<String> names) {
                return Set.of(company);
              }
            },
            ids -> Set.of(recruiter),
            name -> Optional.of("acme"));

    assertThat(registry.companiesNamed(List.of("Acme"))).containsExactly(company);
    assertThat(registry.keyOf("Acme")).contains("acme");
    assertThat(registry.membersOf(List.of(company))).containsExactly(recruiter);
  }

  @Test
  void theRecruitersCompanyCarriesItsNameKeys() {
    var adapter =
        new AuthRecruiterCompany(
            of ->
                Optional.of(
                    new GetRecruiterCompanyUseCase.RecruiterCompany(
                        company, Set.of("acme"), Set.of())));

    assertThat(adapter.companyOf(recruiter))
        .hasValueSatisfying(c -> assertThat(c.nameKeys()).containsExactly("acme"));
  }
}
