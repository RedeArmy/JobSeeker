package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.auth.domain.model.AbuseReport;
import com.usac.jobseeker.auth.domain.model.ReportReason;
import com.usac.jobseeker.auth.domain.model.ReportStatus;
import com.usac.jobseeker.auth.domain.model.ReportTarget;
import com.usac.jobseeker.auth.infrastructure.AuthPostgres;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Las denuncias contra Postgres real: el índice de una abierta por objetivo y el cierre
 * condicional.
 */
class JdbcAbuseReportRepositoryTest {

  private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MICROS);

  private final JdbcClient jdbc = JdbcClient.create(AuthPostgres.dataSource());
  private final JdbcAbuseReportRepository store = new JdbcAbuseReportRepository(jdbc);

  private AccountId account() {
    UUID id = UUID.randomUUID();
    jdbc.sql("insert into accounts (id, is_candidate_enabled) values (:id, true)")
        .param("id", id)
        .update();
    return new AccountId(id);
  }

  private AbuseReport report(AccountId by, ReportTarget kind, UUID target, Instant at) {
    return AbuseReport.open(UUID.randomUUID(), by, kind, target, ReportReason.FRAUD, "Cobra", at);
  }

  @Test
  void aReportIsReadBackWithEveryField() {
    AccountId by = account();
    AbuseReport r = report(by, ReportTarget.JOB_POSTING, UUID.randomUUID(), NOW);

    assertThat(store.insertIfNoneOpen(r)).isTrue();

    assertThat(store.findById(r.id())).contains(r);
    assertThat(store.findById(UUID.randomUUID())).isEmpty();
  }

  @Test
  void aPersonHasAtMostOneOpenReportPerTargetButMayReportAgainOnceItIsResolved() {
    AccountId by = account();
    UUID target = UUID.randomUUID();
    AbuseReport first = report(by, ReportTarget.PROFILE, target, NOW);

    assertThat(store.insertIfNoneOpen(first)).isTrue();
    assertThat(store.insertIfNoneOpen(report(by, ReportTarget.PROFILE, target, NOW))).isFalse();
    assertThat(store.insertIfNoneOpen(report(account(), ReportTarget.PROFILE, target, NOW)))
        .isTrue();
    assertThat(store.insertIfNoneOpen(report(by, ReportTarget.JOB_POSTING, target, NOW))).isTrue();

    assertThat(store.resolveIfOpen(first.id(), ReportStatus.DISMISSED, account(), "no", NOW))
        .isTrue();
    assertThat(store.insertIfNoneOpen(report(by, ReportTarget.PROFILE, target, NOW))).isTrue();
  }

  @Test
  void onlyTheFirstOperatorClosesAReport() {
    AbuseReport r = report(account(), ReportTarget.JOB_POSTING, UUID.randomUUID(), NOW);
    store.insertIfNoneOpen(r);
    AccountId first = account();
    AccountId second = account();

    assertThat(store.resolveIfOpen(r.id(), ReportStatus.ACTIONED, first, "retirada", NOW)).isTrue();
    assertThat(store.resolveIfOpen(r.id(), ReportStatus.DISMISSED, second, null, NOW)).isFalse();

    assertThat(store.findById(r.id()))
        .get()
        .extracting(AbuseReport::status)
        .isEqualTo(ReportStatus.ACTIONED);
  }

  // La cola va de la más antigua a la más reciente y se pagina con desplazamiento.
  @Test
  void theQueueIsOldestFirstAndPaged() {
    AccountId by = account();
    Instant base = Instant.parse("2001-01-01T00:00:00Z");
    AbuseReport old = report(by, ReportTarget.JOB_POSTING, UUID.randomUUID(), base);
    AbuseReport mid = report(by, ReportTarget.JOB_POSTING, UUID.randomUUID(), base.plusSeconds(60));
    AbuseReport recent =
        report(by, ReportTarget.JOB_POSTING, UUID.randomUUID(), base.plusSeconds(120));
    store.insertIfNoneOpen(recent);
    store.insertIfNoneOpen(old);
    store.insertIfNoneOpen(mid);

    assertThat(store.findByStatus(ReportStatus.OPEN, 0, 1000))
        .extracting(AbuseReport::id)
        .containsSubsequence(old.id(), mid.id(), recent.id());
    assertThat(store.findByStatus(ReportStatus.ACTIONED, 0, 5).stream().map(AbuseReport::id))
        .doesNotContain(old.id());
  }

  @Test
  void theDatabaseRefusesAnOversizedNote() {
    AccountId by = account();
    jdbc.sql(
            "insert into abuse_reports (id, reporter_account_id, target_kind, target_id, reason,"
                + " note, created_at) values (:id, :by, 'PROFILE', :target, 'OTHER', :note, now())")
        .param("id", UUID.randomUUID())
        .param("by", by.value())
        .param("target", UUID.randomUUID())
        .param("note", "x".repeat(10))
        .update();

    assertThatThrownBy(
            () ->
                jdbc.sql(
                        "insert into abuse_reports (id, reporter_account_id, target_kind, target_id,"
                            + " reason, note, created_at) values (:id, :by, 'PROFILE', :target,"
                            + " 'OTHER', :note, now())")
                    .param("id", UUID.randomUUID())
                    .param("by", by.value())
                    .param("target", UUID.randomUUID())
                    .param("note", "x".repeat(501))
                    .update())
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
