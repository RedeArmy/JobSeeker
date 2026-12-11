package com.usac.jobseeker.auth.application.usecase.getrecruiterbadge;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterBadge;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GetRecruiterBadgeServiceTest {

  private final AccountId company = new AccountId(UUID.randomUUID());
  private final AccountId independent = new AccountId(UUID.randomUUID());
  private final AccountId stranger = new AccountId(UUID.randomUUID());

  private final GetRecruiterBadgeService service =
      new GetRecruiterBadgeService(
          accounts ->
              Map.of(company, RecruiterBadge.COMPANY, independent, RecruiterBadge.INDEPENDENT));

  @Test
  void everyRequestedAccountGetsABadgeAndTheUnknownOnesGetNone() {
    var all = service.ofAll(List.of(company, independent, stranger));

    assertThat(all)
        .containsEntry(company, RecruiterBadge.COMPANY)
        .containsEntry(independent, RecruiterBadge.INDEPENDENT)
        .containsEntry(stranger, RecruiterBadge.NONE);
    assertThat(service.of(stranger)).isEqualTo(RecruiterBadge.NONE);
    assertThat(service.of(independent)).isEqualTo(RecruiterBadge.INDEPENDENT);
  }
}
