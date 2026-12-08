package com.usac.jobseeker.job.application.usecase.geteligibilityrules;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.job.application.support.EligibilityRulesStorePort;
import com.usac.jobseeker.job.application.support.EligibilityRulesView;
import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.domain.model.JobPosting;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Solo el dueño: para
 * cualquier otro la vacante no existe (404), como en el resto de `job` (TDD de job §5, regla 2).
 */
public class GetEligibilityRulesService implements GetEligibilityRulesUseCase {

  private static final String USE_CASE = "get_eligibility_rules";

  private final EligibilityRulesStorePort rules;
  private final JobChange change;
  private final UseCaseMetricsPort metrics;

  public GetEligibilityRulesService(
      EligibilityRulesStorePort rules, JobChange change, UseCaseMetricsPort metrics) {
    this.rules = Objects.requireNonNull(rules, "rules");
    this.change = Objects.requireNonNull(change, "change");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional(readOnly = true)
  public EligibilityRulesView execute(GetEligibilityRulesQuery query) {
    change.requireRecruiter(USE_CASE, query.owner());
    JobPosting posting = change.requireOwned(USE_CASE, query.owner(), query.id());
    metrics.count(USE_CASE, "found");
    return new EligibilityRulesView(posting, rules.findByPosting(posting.id()));
  }
}
