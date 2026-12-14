package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.getcolleaguepostings.ColleaguePostingsPort.Company;
import com.usac.jobseeker.job.domain.model.JobDetails;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.infrastructure.JobPostgres;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Las vacantes de los colegas (ADR-0035 D11, D14), contra PostgreSQL real. */
class JdbcColleaguePostingsTest {

  private final JdbcClient jdbc = JdbcClient.create(JobPostgres.dataSource());
  private final JdbcJobPostingRepository postings = new JdbcJobPostingRepository(jdbc);
  private final JdbcColleaguePostings colleagues = new JdbcColleaguePostings(jdbc);

  @Test
  void theCompanyOnesAndThePersonalOnesOfItsMembersButNeverOnesOwn() {
    AccountId me = account();
    AccountId colleague = account();
    AccountId former = account();
    AccountId stranger = account();
    UUID company = UUID.randomUUID();
    jdbc.sql("insert into companies (id, name, created_at) values (:id, :name, now())")
        .param("id", company)
        .param("name", "Colegas " + company)
        .update();
    UUID personal = posting(colleague, null);
    UUID ofCompany = posting(former, company);
    posting(me, company);
    posting(former, null);
    posting(stranger, null);

    assertThat(colleagues.postingsOfOthers(me, new Company(company, List.of(me, colleague))))
        .containsExactlyInAnyOrder(personal, ofCompany);
  }

  private AccountId account() {
    AccountId id = new AccountId(UUID.randomUUID());
    jdbc.sql("insert into accounts (id, is_recruiter_enabled) values (:id, true)")
        .param("id", id.value())
        .update();
    return id;
  }

  private UUID posting(AccountId owner, UUID company) {
    JobPosting posting =
        JobPosting.create(
            new JobPostingId(UUID.randomUUID()),
            owner,
            JobDetails.of("Vacante", "d", null, null, null, null, null, null),
            Instant.parse("2026-12-13T10:00:00Z"));
    postings.insert(posting);
    jdbc.sql("update job_postings set company_id = :company where id = :id")
        .param("company", company, java.sql.Types.OTHER)
        .param("id", posting.id().value())
        .update();
    return posting.id().value();
  }
}
