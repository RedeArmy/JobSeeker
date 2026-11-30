package com.usac.jobseeker.cv.application.usecase.anonymizeexpiredaccountdeletions;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;

/**
 * El ciclo de eliminación de la cuenta, que es de `auth` (D1 de tdd/account-lifecycle.md): `cv`
 * nunca lee ni escribe la tabla `accounts` (ARCH-04).
 */
public interface AccountDeletionsPort {

  /** Las cuentas cuyo plazo de gracia venció, las más antiguas primero. */
  List<AccountId> expired(int limit);

  /**
   * Marca la cuenta como anonimizada dentro de la transacción en curso; `false` si ya no estaba
   * pendiente con el plazo vencido (se canceló, u otra pasada la cerró).
   */
  boolean complete(AccountId account);
}
