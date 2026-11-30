package com.usac.jobseeker.cv.application.usecase.anonymizeexpiredaccountdeletions;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.anonymizeprofiledata.AnonymizeProfileDataCommand;
import com.usac.jobseeker.cv.application.usecase.anonymizeprofiledata.AnonymizeProfileDataUseCase;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Una cuenta, en una transacción (tdd/account-lifecycle.md §4): primero la marca en `auth`, que es
 * el *compare-and-set* contra una cancelación de último momento, y solo si gana anonimiza los datos
 * de `cv`. Si la anonimización falla, la marca se deshace con ella y la próxima pasada lo
 * reintenta. Es un bean aparte del lote para que cada cuenta tenga su propia transacción.
 */
public class AnonymizeExpiredAccount {

  private final AccountDeletionsPort accounts;
  private final AnonymizeProfileDataUseCase profileData;

  public AnonymizeExpiredAccount(
      AccountDeletionsPort accounts, AnonymizeProfileDataUseCase anonymize) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.profileData = Objects.requireNonNull(anonymize, "anonymize");
  }

  /** `true` si esta llamada anonimizó la cuenta; `false` si ya no estaba pendiente. */
  @Transactional
  public boolean anonymize(AccountId account) {
    if (!accounts.complete(account)) {
      return false;
    }
    profileData.execute(new AnonymizeProfileDataCommand(account));
    return true;
  }
}
