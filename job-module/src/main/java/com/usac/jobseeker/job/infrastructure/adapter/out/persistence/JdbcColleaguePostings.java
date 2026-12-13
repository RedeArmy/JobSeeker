package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.getcolleaguepostings.ColleaguePostingsPort;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Adaptador JDBC de las vacantes de los colegas (ADR-0032). */
public class JdbcColleaguePostings implements ColleaguePostingsPort {

  private final JdbcClient jdbc;

  public JdbcColleaguePostings(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  // Todo se mide contra la empresa (D14): vale la vacante publicada para ella y la personal de
  // quien
  // hoy es miembro.
  @Override
  public List<UUID> postingsOfOthers(AccountId recruiter, Company company) {
    return jdbc.sql(
            "select id from job_postings where recruiter_account_id <> :recruiter and"
                + " (company_id = :company or (company_id is null"
                + " and recruiter_account_id = any(cast(:members as uuid[]))))")
        .param("recruiter", recruiter.value())
        .param("company", company.id())
        .param("members", company.members().stream().map(AccountId::value).toArray(UUID[]::new))
        .query(UUID.class)
        .list();
  }
}
