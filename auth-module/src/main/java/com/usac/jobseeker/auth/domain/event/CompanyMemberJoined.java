package com.usac.jobseeker.auth.domain.event;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.UUID;

/**
 * Un operador aprobó la pertenencia de un reclutador a una empresa (ADR-0024). `job` pasa a la
 * empresa las preguntas guardadas personales de la cuenta (BR-APPQ-12). Solo identificadores
 * (BR-DATA-01).
 */
public final class CompanyMemberJoined {

  public static final String AGGREGATE_TYPE = "account";
  public static final String EVENT_TYPE = "company.member_joined";

  private CompanyMemberJoined() {}

  public static String payload(AccountId account, UUID companyId) {
    return "{\"accountId\":\"" + account + "\",\"companyId\":\"" + companyId + "\"}";
  }
}
