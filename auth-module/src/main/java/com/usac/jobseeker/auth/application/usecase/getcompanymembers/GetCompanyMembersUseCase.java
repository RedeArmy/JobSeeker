package com.usac.jobseeker.auth.application.usecase.getcompanymembers;

import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/**
 * Las cuentas con pertenencia activa en alguna de las empresas. Lo usa `cv` para ocultar las
 * vacantes de una empresa excluida también cuando se publicaron sin ella (ADR-0035 D5, D14).
 */
public interface GetCompanyMembersUseCase {

  Set<AccountId> execute(Collection<UUID> companyIds);
}
