package com.usac.jobseeker.auth.application.usecase.configurebackup;

import com.usac.jobseeker.auth.application.support.BackupEligibility;
import com.usac.jobseeker.auth.application.support.CompanyStorePort;
import com.usac.jobseeker.auth.application.support.NoticeStorePort;
import com.usac.jobseeker.auth.application.usecase.getrecruiterverification.RecruiterVerificationReadPort;
import com.usac.jobseeker.auth.domain.model.CompanyMembership;
import com.usac.jobseeker.auth.domain.model.NoticeType;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). El titular debe ser miembro
 * activo (`409 INVALID_STATE`) y estar verificado (`422` en `verification`, ADR-0029), y el elegido
 * debe poder respaldarlo (BR-ACCT-13); un colega de otra empresa y una cuenta inexistente dan el
 * mismo `NOT_ELIGIBLE`, sin confirmar quién existe. Designar de nuevo al mismo no pide otra
 * aceptación.
 */
public class ConfigureBackupService implements ConfigureBackupUseCase {

  private static final String USE_CASE = "configure_backup";

  private final CompanyStorePort companies;
  private final NoticeStorePort notices;
  private final BackupEligibility eligibility;
  private final UseCaseMetricsPort metrics;
  private final RecruiterVerificationReadPort verifications;
  private final Clock clock;

  public ConfigureBackupService(
      CompanyStorePort companies,
      NoticeStorePort notices,
      BackupEligibility eligibility,
      RecruiterVerificationReadPort verifications,
      UseCaseMetricsPort metrics,
      Clock clock) {
    this.companies = Objects.requireNonNull(companies, "companies");
    this.notices = Objects.requireNonNull(notices, "notices");
    this.eligibility = Objects.requireNonNull(eligibility, "eligibility");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.verifications = Objects.requireNonNull(verifications, "verifications");
  }

  @Override
  @Transactional
  public void execute(ConfigureBackupCommand command) {
    CompanyMembership mine =
        companies
            .liveMembership(command.owner())
            .filter(CompanyMembership::isActive)
            .orElseThrow(
                () -> {
                  metrics.count(USE_CASE, "not_member");
                  return new InvalidStateException();
                });
    // ADR-0029 enmienda 1: designar a quién irán los procesos, con sus candidatos, exige que quien
    // designa esté verificado; pertenecer a la empresa no basta.
    if (verifications
        .findOfActiveRecruiter(command.owner())
        .filter(v -> v == RecruiterVerification.VERIFIED)
        .isEmpty()) {
      metrics.count(USE_CASE, "not_verified");
      throw new ValidationFailedException(List.of(new FieldViolation("verification", "REQUIRED")));
    }
    if (command.owner().equals(command.backup())
        || !eligibility.eligible(command.backup(), mine.companyId())) {
      metrics.count(USE_CASE, "not_eligible");
      throw new ValidationFailedException(
          List.of(new FieldViolation("backupAccountId", "NOT_ELIGIBLE")));
    }
    boolean unchanged =
        companies
            .backupOf(command.owner())
            .filter(
                b -> b.backup().equals(command.backup()) && b.companyId().equals(mine.companyId()))
            .isPresent();
    if (unchanged) {
      metrics.count(USE_CASE, "unchanged");
      return;
    }
    Instant now = clock.instant();
    companies.saveBackup(command.owner(), command.backup(), mine.companyId(), now);
    notices.add(command.backup(), NoticeType.BACKUP_REQUESTED, now);
    metrics.count(USE_CASE, "requested");
  }
}
