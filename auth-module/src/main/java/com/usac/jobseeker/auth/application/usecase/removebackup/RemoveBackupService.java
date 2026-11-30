package com.usac.jobseeker.auth.application.usecase.removebackup;

import com.usac.jobseeker.auth.application.support.CompanyStorePort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config`; quitar sin tenerlo no es un error. */
public class RemoveBackupService implements RemoveBackupUseCase {

  private final CompanyStorePort companies;
  private final UseCaseMetricsPort metrics;

  public RemoveBackupService(CompanyStorePort companies, UseCaseMetricsPort metrics) {
    this.companies = Objects.requireNonNull(companies, "companies");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional
  public void execute(AccountId owner) {
    metrics.count("remove_backup", companies.removeBackup(owner) ? "removed" : "nothing");
  }
}
