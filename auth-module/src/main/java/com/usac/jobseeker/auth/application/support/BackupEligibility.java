package com.usac.jobseeker.auth.application.support;

import com.usac.jobseeker.auth.application.usecase.getrecruiterverification.RecruiterVerificationReadPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import java.util.Objects;
import java.util.UUID;

/**
 * BR-ACCT-13: puede respaldar quien es un reclutador activo (ni en eliminación ni borrado), no está
 * suspendido y es miembro activo de esa empresa. Se comprueba al configurar, al aceptar y otra vez
 * al traspasar, porque cualquiera de esas condiciones puede haber cambiado entre medias.
 */
public class BackupEligibility {

  private final CompanyStorePort companies;
  private final RecruiterVerificationReadPort recruiters;

  public BackupEligibility(CompanyStorePort companies, RecruiterVerificationReadPort recruiters) {
    this.companies = Objects.requireNonNull(companies, "companies");
    this.recruiters = Objects.requireNonNull(recruiters, "recruiters");
  }

  public boolean eligible(AccountId candidate, UUID companyId) {
    return recruiters
            .findOfActiveRecruiter(candidate)
            .filter(v -> v != RecruiterVerification.SUSPENDED)
            .isPresent()
        && companies
            .liveMembership(candidate)
            .filter(m -> m.isActive() && companyId.equals(m.companyId()))
            .isPresent();
  }
}
