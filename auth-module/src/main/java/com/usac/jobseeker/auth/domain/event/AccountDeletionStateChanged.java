package com.usac.jobseeker.auth.domain.event;

import com.usac.jobseeker.common.domain.model.AccountId;

/**
 * La eliminación se pidió o se canceló (BR-DATA-04): `job` traspasa las vacantes al respaldo o las
 * devuelve (BR-JOB-24 y 25). El consumidor relee el estado de la cuenta, así que el orden de
 * llegada no importa.
 */
public final class AccountDeletionStateChanged {

  public static final String AGGREGATE_TYPE = "account";
  public static final String REQUESTED = "account.deletion_requested";
  public static final String CANCELLED = "account.deletion_cancelled";

  private AccountDeletionStateChanged() {}

  public static String payload(AccountId account) {
    return "{\"accountId\":\"" + account + "\"}";
  }
}
