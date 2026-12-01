package com.usac.jobseeker.auth.application.usecase.listrecruiters;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** BR-ACCT-11: la cola de verificación es solo de operadores. */
class ListRecruitersServiceTest {

  private final AccountId operator = new AccountId(UUID.randomUUID());
  private final List<Long> offsets = new ArrayList<>();
  private int available = 3;

  private final ListRecruitersService service =
      new ListRecruitersService(
          operator::equals,
          (verification, offset, limit) -> {
            offsets.add(offset);
            return IntStream.range(0, Math.min(limit, available))
                .mapToObj(
                    i -> new RecruiterSummary(new AccountId(UUID.randomUUID()), Instant.EPOCH))
                .toList();
          },
          (useCase, outcome) -> {});

  private RecruiterPage page(AccountId who, int page, int size) {
    return service.execute(
        new ListRecruitersQuery(who, RecruiterVerification.UNVERIFIED, page, size));
  }

  @Test
  void aPageSaysWhetherThereIsAnotherWithoutReturningTheExtraOne() {
    assertThat(page(operator, 0, 2))
        .satisfies(
            p -> {
              assertThat(p.items()).hasSize(2);
              assertThat(p.hasNext()).isTrue();
            });
    assertThat(page(operator, 1, 5).hasNext()).isFalse();
    assertThat(offsets).containsExactly(0L, 5L);
  }

  @Test
  void whoIsNotAnOperatorSeesNothingAndABadPageIsRejected() {
    AccountId other = new AccountId(UUID.randomUUID());
    assertThatThrownBy(() -> page(other, 0, 20)).isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> page(operator, -1, 20)).isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> page(operator, 0, 51)).isInstanceOf(ValidationFailedException.class);
    assertThat(offsets).isEmpty();
  }
}
