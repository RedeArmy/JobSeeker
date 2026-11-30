package com.usac.jobseeker.job.application.usecase.listorphanedpostings;

import com.usac.jobseeker.common.application.security.OperatorPolicyPort;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.OrphanedPostings;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02); ADR-0029. */
public class ListOrphanedPostingsService implements ListOrphanedPostingsUseCase {

  private final OperatorPolicyPort operators;
  private final OrphanedPostings orphans;

  public ListOrphanedPostingsService(OperatorPolicyPort operators, OrphanedPostings orphans) {
    this.operators = Objects.requireNonNull(operators, "operators");
    this.orphans = Objects.requireNonNull(orphans, "orphans");
  }

  @Override
  @Transactional(readOnly = true)
  public List<Orphan> execute(AccountId operator) {
    if (!operators.isOperator(operator)) {
      throw new NotFoundException();
    }
    return orphans.find().stream()
        .map(
            o ->
                new Orphan(
                    o.posting().id().value(),
                    o.posting().details().title(),
                    o.posting().status().name(),
                    o.companyId(),
                    o.posting().recruiterAccountId().value()))
        .toList();
  }
}
