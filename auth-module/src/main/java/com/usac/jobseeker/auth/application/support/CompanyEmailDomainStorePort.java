package com.usac.jobseeker.auth.application.support;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Puerto de salida de `company_email_domains` (ADR-0024 enmienda 1). */
public interface CompanyEmailDomainStorePort {

  /** Los dominios de la empresa, en orden alfabético. */
  List<String> domainsOf(UUID companyId);

  /** Añade el dominio a la empresa; un dominio pertenece a una sola empresa. */
  AddResult add(UUID companyId, String domain, Instant now);

  /** Qué pasó al añadir. */
  enum AddResult {
    ADDED,
    ALREADY_THERE,
    TAKEN_BY_ANOTHER,
    NO_SUCH_COMPANY
  }

  /** `false` si esa empresa no tenía ese dominio. */
  boolean remove(UUID companyId, String domain);
}
