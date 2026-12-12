package com.usac.jobseeker.job.infrastructure.adapter.out.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterBadge;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuthRecruiterBadgesTest {

  @Test
  void theBadgeComesFromTheAuthUseCaseUnchanged() {
    var account = new AccountId(UUID.randomUUID());
    var badges =
        new AuthRecruiterBadges(
            new com.usac.jobseeker.auth.application.usecase.getrecruiterbadge
                .GetRecruiterBadgeUseCase() {
              @Override
              public RecruiterBadge of(AccountId asked) {
                return asked.equals(account) ? RecruiterBadge.INDEPENDENT : RecruiterBadge.NONE;
              }

              @Override
              public java.util.Map<AccountId, RecruiterBadge> ofAll(
                  java.util.Collection<AccountId> accounts) {
                return java.util.Map.of();
              }
            });

    assertThat(badges.badgeOf(account)).isEqualTo(RecruiterBadge.INDEPENDENT);
    assertThat(badges.badgeOf(new AccountId(UUID.randomUUID()))).isEqualTo(RecruiterBadge.NONE);
  }
}
