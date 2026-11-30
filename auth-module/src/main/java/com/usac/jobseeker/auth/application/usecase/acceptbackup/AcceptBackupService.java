package com.usac.jobseeker.auth.application.usecase.acceptbackup;

import com.usac.jobseeker.auth.application.support.BackupEligibility;
import com.usac.jobseeker.auth.application.support.CompanyStorePort;
import com.usac.jobseeker.auth.application.support.NoticeStorePort;
import com.usac.jobseeker.auth.domain.model.NoticeType;
import com.usac.jobseeker.auth.domain.model.RecruiterBackup;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Solo acepta el designado y
 * mientras siga pudiendo respaldar; si no, `404`: la designación no existe para él.
 */
public class AcceptBackupService implements AcceptBackupUseCase {

  private static final String USE_CASE = "accept_backup";

  private final CompanyStorePort companies;
  private final NoticeStorePort notices;
  private final BackupEligibility eligibility;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;

  public AcceptBackupService(
      CompanyStorePort companies,
      NoticeStorePort notices,
      BackupEligibility eligibility,
      UseCaseMetricsPort metrics,
      Clock clock) {
    this.companies = Objects.requireNonNull(companies, "companies");
    this.notices = Objects.requireNonNull(notices, "notices");
    this.eligibility = Objects.requireNonNull(eligibility, "eligibility");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public void execute(AcceptBackupCommand command) {
    RecruiterBackup link =
        companies
            .backupOf(command.owner())
            .filter(b -> b.backup().equals(command.backup()))
            .filter(b -> eligibility.eligible(command.backup(), b.companyId()))
            .orElseThrow(
                () -> {
                  metrics.count(USE_CASE, "not_found");
                  return new NotFoundException();
                });
    if (link.accepted()) {
      return;
    }
    Instant now = clock.instant();
    if (companies.acceptBackup(command.owner(), command.backup(), now)) {
      notices.add(command.owner(), NoticeType.BACKUP_ACCEPTED, now);
      metrics.count(USE_CASE, "accepted");
    }
  }
}
