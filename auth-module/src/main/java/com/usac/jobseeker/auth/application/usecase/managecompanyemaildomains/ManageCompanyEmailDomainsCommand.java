package com.usac.jobseeker.auth.application.usecase.managecompanyemaildomains;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/** Un operador añade o quita un dominio de correo de una empresa aprobada. */
public record ManageCompanyEmailDomainsCommand(
    AccountId operator, UUID companyId, String domain, boolean add) {

  public ManageCompanyEmailDomainsCommand {
    Objects.requireNonNull(operator, "operator");
    Objects.requireNonNull(companyId, "companyId");
  }
}
