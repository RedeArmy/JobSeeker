package com.usac.jobseeker.auth.domain.event;

import com.usac.jobseeker.common.domain.model.AccountId;

/**
 * La cuenta pasó a `ANONYMIZED` (BR-DATA-05): dispara la cascada a Clavaris (BR-DATA-06), que va
 * fuera de la transacción del lote (ADR-0016). Solo lleva el identificador (BR-DATA-01).
 */
public final class AccountAnonymized {

  public static final String AGGREGATE_TYPE = "account";
  public static final String EVENT_TYPE = "account.anonymized";

  private AccountAnonymized() {}

  /** El JSON de la carga, a mano: un UUID no tiene nada que escapar. */
  public static String payload(AccountId accountId) {
    return "{\"accountId\":\"" + accountId + "\"}";
  }
}
