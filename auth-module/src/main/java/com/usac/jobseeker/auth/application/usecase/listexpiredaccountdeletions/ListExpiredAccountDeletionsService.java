package com.usac.jobseeker.auth.application.usecase.listexpiredaccountdeletions;

import com.usac.jobseeker.auth.application.support.AccountDeletionStorePort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Recorre por condición
 * vencida y no por «tick» exacto (`domain-model.md` §4.2): una pasada que se saltó la recoge la
 * siguiente. La lista es solo una propuesta: cada cuenta se vuelve a comprobar al marcarla.
 */
public class ListExpiredAccountDeletionsService implements ListExpiredAccountDeletionsUseCase {

  private final AccountDeletionStorePort accounts;
  private final Clock clock;

  public ListExpiredAccountDeletionsService(AccountDeletionStorePort accounts, Clock clock) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional(readOnly = true)
  public List<AccountId> execute(ListExpiredAccountDeletionsQuery query) {
    return accounts.findExpiredDeletions(clock.instant(), query.limit());
  }
}
