package com.usac.jobseeker.ats.infrastructure.adapter.out.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.application.usecase.getrecruiterbadge.GetRecruiterBadgeUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterBadge;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** `ats` sabe si quien contacta es independiente por la insignia que publica `auth`. */
class AuthRecruiterKindTest {

  private final AccountId recruiter = new AccountId(UUID.randomUUID());

  private boolean isIndependent(RecruiterBadge badge) {
    return new AuthRecruiterKind(
            new GetRecruiterBadgeUseCase() {
              @Override
              public RecruiterBadge of(AccountId account) {
                assertThat(account).isEqualTo(recruiter);
                return badge;
              }

              @Override
              public Map<AccountId, RecruiterBadge> ofAll(Collection<AccountId> accounts) {
                throw new AssertionError("la cuota pregunta por una sola cuenta");
              }
            })
        .isIndependent(recruiter);
  }

  @Test
  void onlyTheIndependentBadgeCountsAsIndependent() {
    assertThat(isIndependent(RecruiterBadge.INDEPENDENT)).isTrue();
    assertThat(isIndependent(RecruiterBadge.COMPANY)).isFalse();
    assertThat(isIndependent(RecruiterBadge.NONE)).isFalse();
  }
}
