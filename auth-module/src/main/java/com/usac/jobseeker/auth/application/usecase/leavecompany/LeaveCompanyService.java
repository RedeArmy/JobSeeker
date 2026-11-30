package com.usac.jobseeker.auth.application.usecase.leavecompany;

import com.usac.jobseeker.auth.application.support.CompanyDeparture;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class LeaveCompanyService implements LeaveCompanyUseCase {

  private static final String USE_CASE = "leave_company";

  private final CompanyDeparture departure;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;

  public LeaveCompanyService(CompanyDeparture departure, UseCaseMetricsPort metrics, Clock clock) {
    this.departure = Objects.requireNonNull(departure, "departure");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public void execute(AccountId account) {
    if (!departure.leave(account, clock.instant())) {
      metrics.count(USE_CASE, "nothing");
      throw new NotFoundException();
    }
    metrics.count(USE_CASE, "left");
  }
}
