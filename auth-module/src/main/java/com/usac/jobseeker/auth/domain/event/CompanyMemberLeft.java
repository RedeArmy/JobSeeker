package com.usac.jobseeker.auth.domain.event;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Optional;
import java.util.UUID;

/**
 * Un reclutador dejó la empresa (BR-ACCT-14). Lleva quién era su respaldo aceptado porque la misma
 * transacción retira la designación (BR-ACCT-17); `job` vuelve a comprobar que siga siendo válido.
 * Solo identificadores (BR-DATA-01).
 */
public final class CompanyMemberLeft {

  public static final String AGGREGATE_TYPE = "account";
  public static final String EVENT_TYPE = "company.member_left";

  private CompanyMemberLeft() {}

  public static String payload(AccountId account, UUID companyId, Optional<AccountId> backup) {
    return "{\"accountId\":\""
        + account
        + "\",\"companyId\":\""
        + companyId
        + "\""
        + backup.map(b -> ",\"backupId\":\"" + b + "\"").orElse("")
        + "}";
  }
}
