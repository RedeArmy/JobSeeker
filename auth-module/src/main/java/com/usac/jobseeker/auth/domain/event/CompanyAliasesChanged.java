package com.usac.jobseeker.auth.domain.event;

import java.util.UUID;

/**
 * Un operador añadió o quitó un alias de una empresa (ADR-0024 enmienda 1). `cv` vuelve a enlazar
 * las experiencias que coinciden (ADR-0035 D4). Solo el identificador de la empresa (BR-DATA-01).
 */
public final class CompanyAliasesChanged {

  public static final String AGGREGATE_TYPE = "company";
  public static final String EVENT_TYPE = "company.aliases_changed";

  private CompanyAliasesChanged() {}

  public static String payload(UUID companyId) {
    return "{\"companyId\":\"" + companyId + "\"}";
  }
}
