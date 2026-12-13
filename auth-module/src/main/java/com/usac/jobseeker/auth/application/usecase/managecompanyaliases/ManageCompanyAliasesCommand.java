package com.usac.jobseeker.auth.application.usecase.managecompanyaliases;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import java.util.UUID;

/** Un operador añade o quita un alias de una empresa aprobada. */
public record ManageCompanyAliasesCommand(
    AccountId operator, UUID companyId, String alias, boolean add) {

  public ManageCompanyAliasesCommand {
    Objects.requireNonNull(operator, "operator");
    Objects.requireNonNull(companyId, "companyId");
  }
}
