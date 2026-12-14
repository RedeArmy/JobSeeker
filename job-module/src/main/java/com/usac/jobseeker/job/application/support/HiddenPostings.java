package com.usac.jobseeker.job.application.support;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Set;
import java.util.UUID;

/**
 * De quién no ve vacantes este candidato (ADR-0035 D3, D5, D18): empresas y cuentas de reclutador.
 * Ni una invitación directa lo levanta: aquella salta las reglas de elegibilidad, no la voluntad de
 * las personas.
 */
public record HiddenPostings(Set<UUID> companies, Set<AccountId> recruiters) {

  public static final HiddenPostings NONE = new HiddenPostings(Set.of(), Set.of());

  public HiddenPostings {
    companies = Set.copyOf(companies);
    recruiters = Set.copyOf(recruiters);
  }
}
