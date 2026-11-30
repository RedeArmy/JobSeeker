package com.usac.jobseeker.cv.application.usecase.anonymizeexpiredaccountdeletions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.anonymizeprofiledata.AnonymizeProfileDataCommand;
import com.usac.jobseeker.cv.application.usecase.anonymizeprofiledata.AnonymizeProfileDataUseCase;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * El lote (BR-DATA-05): por cada cuenta vencida, primero la marca en `auth` y solo si gana
 * anonimiza los datos de `cv`; una cuenta que falla no detiene a las demás.
 */
class AnonymizeExpiredAccountDeletionsTest {

  private final AccountId first = new AccountId(UUID.randomUUID());
  private final AccountId cancelled = new AccountId(UUID.randomUUID());
  private final AccountId broken = new AccountId(UUID.randomUUID());
  private final List<AccountId> due = new ArrayList<>(List.of(first, cancelled, broken));
  private final Set<AccountId> stillPending = new HashSet<>(Set.of(first, broken));
  private final List<AccountId> completed = new ArrayList<>();
  private final List<AccountId> anonymized = new ArrayList<>();
  private final List<String> metrics = new ArrayList<>();
  private final List<Integer> limits = new ArrayList<>();

  private final AccountDeletionsPort accounts =
      new AccountDeletionsPort() {
        @Override
        public List<AccountId> expired(int limit) {
          limits.add(limit);
          return due;
        }

        @Override
        public boolean complete(AccountId account) {
          completed.add(account);
          return stillPending.remove(account);
        }
      };

  private final AnonymizeProfileDataUseCase profileData =
      (AnonymizeProfileDataCommand command) -> {
        if (command.accountId().equals(broken)) {
          throw new IllegalStateException("fallo de prueba");
        }
        anonymized.add(command.accountId());
        return AnonymizeProfileDataUseCase.Result.ANONYMIZED;
      };

  private final AnonymizeExpiredAccountDeletionsService batch =
      new AnonymizeExpiredAccountDeletionsService(
          accounts,
          new AnonymizeExpiredAccount(accounts, profileData),
          (u, o) -> metrics.add(u + ":" + o),
          25);

  @Test
  void eachDueAccountIsMarkedThenAnonymizedAndACancelledOneIsLeftAlone() {
    var result = batch.execute();

    assertThat(limits).containsExactly(25);
    assertThat(completed).containsExactly(first, cancelled, broken);
    assertThat(anonymized).containsExactly(first);
    assertThat(result).isEqualTo(new AnonymizeExpiredAccountDeletionsUseCase.Result(3, 1, 1, 1));
    assertThat(metrics).containsExactly("anonymize_expired_account_deletions:partial");
  }

  @Test
  void aPassWithNothingDueReportsOk() {
    due.clear();

    assertThat(batch.execute().found()).isZero();
    assertThat(metrics).containsExactly("anonymize_expired_account_deletions:ok");
  }

  @Test
  void theBatchSizeMustBePositive() {
    var step = new AnonymizeExpiredAccount(accounts, profileData);

    assertThatThrownBy(
            () -> new AnonymizeExpiredAccountDeletionsService(accounts, step, (u, o) -> {}, 0))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
