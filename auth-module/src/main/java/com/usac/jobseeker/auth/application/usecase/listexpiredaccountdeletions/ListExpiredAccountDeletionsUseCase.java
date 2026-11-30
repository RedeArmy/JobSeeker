package com.usac.jobseeker.auth.application.usecase.listexpiredaccountdeletions;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;

/** Puerto de entrada interno: las cuentas cuyo plazo de gracia venció, para el lote de `cv`. */
public interface ListExpiredAccountDeletionsUseCase {

  List<AccountId> execute(ListExpiredAccountDeletionsQuery query);
}
