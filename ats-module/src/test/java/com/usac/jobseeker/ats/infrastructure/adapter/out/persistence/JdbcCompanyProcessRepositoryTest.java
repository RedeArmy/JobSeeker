package com.usac.jobseeker.ats.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.infrastructure.AtsPostgres;
import com.usac.jobseeker.ats.infrastructure.AtsPostgres.Parties;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Los procesos que restringen el contacto (ADR-0035 D11, D12), contra PostgreSQL real. */
class JdbcCompanyProcessRepositoryTest {

  private final JdbcClient jdbc = JdbcClient.create(AtsPostgres.dataSource());
  private final JdbcCompanyProcessRepository processes = new JdbcCompanyProcessRepository(jdbc);
  private final JdbcApplicationRepository applications = new JdbcApplicationRepository(jdbc);
  private final Parties parties = AtsPostgres.parties(jdbc);

  @Test
  void onlyLiveProcessesBlockColleaguesButAnyProcessCountsForThePosting() {
    var submission =
        Application.submit(
            new ApplicationId(UUID.randomUUID()),
            parties.profile(),
            new AccountId(parties.account()),
            parties.job(),
            parties.cvFile(),
            UUID.randomUUID(),
            Instant.parse("2026-12-13T10:00:00Z"));
    applications.insertIfNoneOpen(submission.application(), submission.change());
    AccountId candidate = new AccountId(parties.account());

    assertThat(processes.activeCandidates(List.of(parties.job()))).containsExactly(candidate);
    assertThat(processes.activeCandidates(List.of())).isEmpty();
    assertThat(processes.candidatesOf(parties.job())).containsExactly(candidate);
    assertThat(processes.candidatesOf(UUID.randomUUID())).isEmpty();

    jdbc.sql("update applications set status = 'WITHDRAWN' where id = :id")
        .param("id", submission.application().id().value())
        .update();
    assertThat(processes.activeCandidates(List.of(parties.job()))).isEmpty();
    assertThat(processes.candidatesOf(parties.job())).containsExactly(candidate);
  }
}
