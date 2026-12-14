package com.usac.jobseeker.ats.infrastructure.adapter.in.matching;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.ats.application.usecase.getcompanyprocesses.GetCompanyProcessesUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AtsCompanyProcessesTest {

  private final AccountId recruiter = new AccountId(UUID.randomUUID());
  private final Set<AccountId> people = Set.of(new AccountId(UUID.randomUUID()));

  @Test
  void itDelegatesToTheUseCase() {
    var adapter =
        new AtsCompanyProcesses(
            new GetCompanyProcessesUseCase() {
              @Override
              public Set<AccountId> inProcessWithColleagues(AccountId of) {
                return people;
              }

              @Override
              public Set<AccountId> alreadyApplied(AccountId of, UUID posting) {
                return people;
              }

              @Override
              public Set<AccountId> processedBefore(AccountId of, Set<AccountId> among) {
                return among;
              }
            });

    assertThat(adapter.inProcessWithColleagues(recruiter)).isEqualTo(people);
    assertThat(adapter.alreadyApplied(recruiter, UUID.randomUUID())).isEqualTo(people);
    assertThat(adapter.processedBefore(recruiter, people)).isEqualTo(people);
  }
}
