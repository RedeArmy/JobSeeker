package com.usac.jobseeker.auth.application.usecase.listpendingmemberships;

import com.usac.jobseeker.auth.application.support.CompanyStorePort;
import com.usac.jobseeker.auth.domain.model.CompanyMembership;
import com.usac.jobseeker.common.application.security.OperatorPolicyPort;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02); ADR-0029. */
public class ListPendingMembershipsService implements ListPendingMembershipsUseCase {

  // La cola de un piloto cabe en una página; si crece, se pagina.
  static final int LIMIT = 200;

  private final OperatorPolicyPort operators;
  private final CompanyStorePort companies;

  public ListPendingMembershipsService(OperatorPolicyPort operators, CompanyStorePort companies) {
    this.operators = Objects.requireNonNull(operators, "operators");
    this.companies = Objects.requireNonNull(companies, "companies");
  }

  @Override
  @Transactional(readOnly = true)
  public List<CompanyMembership> execute(AccountId operator) {
    if (!operators.isOperator(operator)) {
      throw new NotFoundException();
    }
    return companies.pendingRequests(LIMIT);
  }
}
