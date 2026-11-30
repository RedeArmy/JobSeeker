package com.usac.jobseeker.cv.infrastructure.adapter.out.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.application.usecase.completeaccountdeletion.CompleteAccountDeletionCommand;
import com.usac.jobseeker.auth.application.usecase.listexpiredaccountdeletions.ListExpiredAccountDeletionsQuery;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.infrastructure.adapter.in.scheduled.AccountAnonymizationJob;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** El adaptador solo traduce a los casos de uso de `auth`; el job solo dispara el lote. */
class AuthAccountDeletionsTest {

  private final AccountId account = new AccountId(UUID.randomUUID());
  private final List<Object> calls = new ArrayList<>();

  @Test
  void itAsksAuthForTheDueAccountsAndToCompleteOne() {
    var adapter =
        new AuthAccountDeletions(
            query -> {
              calls.add(query);
              return List.of(account);
            },
            command -> {
              calls.add(command);
              return true;
            });

    assertThat(adapter.expired(9)).containsExactly(account);
    assertThat(adapter.complete(account)).isTrue();
    assertThat(calls)
        .containsExactly(
            new ListExpiredAccountDeletionsQuery(9), new CompleteAccountDeletionCommand(account));
  }

  @Test
  void theJobRunsTheBatch() {
    List<String> runs = new ArrayList<>();
    new AccountAnonymizationJob(
            () -> {
              runs.add("run");
              return null;
            })
        .run();

    assertThat(runs).containsExactly("run");
  }
}
