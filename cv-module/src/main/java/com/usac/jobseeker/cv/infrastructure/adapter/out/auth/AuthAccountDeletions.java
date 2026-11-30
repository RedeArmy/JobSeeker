package com.usac.jobseeker.cv.infrastructure.adapter.out.auth;

import com.usac.jobseeker.auth.application.usecase.completeaccountdeletion.CompleteAccountDeletionCommand;
import com.usac.jobseeker.auth.application.usecase.completeaccountdeletion.CompleteAccountDeletionUseCase;
import com.usac.jobseeker.auth.application.usecase.listexpiredaccountdeletions.ListExpiredAccountDeletionsQuery;
import com.usac.jobseeker.auth.application.usecase.listexpiredaccountdeletions.ListExpiredAccountDeletionsUseCase;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.anonymizeexpiredaccountdeletions.AccountDeletionsPort;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * El ciclo de eliminación, preguntado a `auth` por sus casos de uso públicos (ARCH-04). La marca se
 * une a la transacción de `cv` que la llama: o quedan las dos cosas, o ninguna.
 */
@Component
public class AuthAccountDeletions implements AccountDeletionsPort {

  private final ListExpiredAccountDeletionsUseCase list;
  private final CompleteAccountDeletionUseCase completion;

  public AuthAccountDeletions(
      ListExpiredAccountDeletionsUseCase list, CompleteAccountDeletionUseCase complete) {
    this.list = list;
    this.completion = complete;
  }

  @Override
  public List<AccountId> expired(int limit) {
    return list.execute(new ListExpiredAccountDeletionsQuery(limit));
  }

  @Override
  public boolean complete(AccountId account) {
    return completion.execute(new CompleteAccountDeletionCommand(account));
  }
}
