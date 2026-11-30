package com.usac.jobseeker.auth.application.usecase.requestcompanymembership;

import com.usac.jobseeker.auth.application.support.CompanyStorePort;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverification.RecruiterVerificationReadPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import java.time.Clock;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). BR-ACCT-12: solo un
 * reclutador activo pide, y con una solicitud o pertenencia viva no puede pedir otra (`409
 * INVALID_STATE`): para cambiar de empresa primero sale de la actual.
 */
public class RequestCompanyMembershipService implements RequestCompanyMembershipUseCase {

  private static final String USE_CASE = "request_company_membership";

  private final CompanyStorePort companies;
  private final RecruiterVerificationReadPort recruiters;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;

  public RequestCompanyMembershipService(
      CompanyStorePort companies,
      RecruiterVerificationReadPort recruiters,
      UseCaseMetricsPort metrics,
      Clock clock) {
    this.companies = Objects.requireNonNull(companies, "companies");
    this.recruiters = Objects.requireNonNull(recruiters, "recruiters");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public void execute(RequestCompanyMembershipCommand command) {
    if (recruiters.findOfActiveRecruiter(command.account()).isEmpty()) {
      metrics.count(USE_CASE, "forbidden");
      throw new ForbiddenCapabilityException();
    }
    if (!companies.requestMembership(command.account(), command.companyName(), clock.instant())) {
      metrics.count(USE_CASE, "already_member");
      throw new InvalidStateException();
    }
    metrics.count(USE_CASE, "requested");
  }
}
