package com.usac.jobseeker.job.infrastructure.adapter.out.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.application.usecase.getsuccessionplan.GetSuccessionPlanUseCase;
import com.usac.jobseeker.auth.application.usecase.getsuccessionplan.SuccessionPlan;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ActorResolution;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.Actor;
import com.usac.jobseeker.common.domain.model.Capability;
import com.usac.jobseeker.job.application.support.SuccessionPort;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** El adaptador solo traduce lo que responde `auth`. */
class AuthSuccessionTest {

  private final AccountId account = new AccountId(UUID.randomUUID());
  private final UUID company = UUID.randomUUID();
  private final List<String> notified = new ArrayList<>();
  private ActorResolution resolution =
      new ActorResolution.Resolved(new Actor(account, Set.of(Capability.RECRUITER)));

  private final AuthSuccession adapter =
      new AuthSuccession(
          new GetSuccessionPlanUseCase() {
            @Override
            public SuccessionPlan execute(AccountId who) {
              return new SuccessionPlan(Optional.of(company), Optional.of(account));
            }

            @Override
            public boolean canReceive(AccountId backup, UUID companyId) {
              return companyId.equals(company);
            }
          },
          query -> resolution,
          (who, type) -> notified.add(type));

  @Test
  void thePlanReceptionAndNoticesAreTranslated() {
    assertThat(adapter.plan(account))
        .isEqualTo(new SuccessionPort.Plan(Optional.of(company), Optional.of(account)));
    assertThat(adapter.canReceive(account, company)).isTrue();
    adapter.notify(account, "POSTINGS_RECEIVED");
    assertThat(notified).containsExactly("POSTINGS_RECEIVED");
  }

  @Test
  void theStandingFollowsTheResolution() {
    assertThat(adapter.standing(account)).isEqualTo(SuccessionPort.Standing.ACTIVE);
    resolution = new ActorResolution.Rejected(ActorResolution.Reason.PENDING_DELETION);
    assertThat(adapter.standing(account)).isEqualTo(SuccessionPort.Standing.PENDING_DELETION);
    resolution = new ActorResolution.Rejected(ActorResolution.Reason.ANONYMIZED);
    assertThat(adapter.standing(account)).isEqualTo(SuccessionPort.Standing.GONE);
  }
}
