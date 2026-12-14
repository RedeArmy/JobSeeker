package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.getcolleaguepostings.ColleaguePostingsPort;
import com.usac.jobseeker.job.application.usecase.getcompanypostings.CompanyPosting;
import com.usac.jobseeker.job.application.usecase.getcompanypostings.CompanyPostingsPort;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Adaptador JDBC de las vacantes de los colegas (ADR-0032). */
public class JdbcColleaguePostings implements ColleaguePostingsPort, CompanyPostingsPort {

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

  // Para un independiente `companyId` es nulo: solo cuentan sus vacantes personales.
  @Override
  public List<CompanyPosting> of(UUID companyId, Collection<AccountId> owners) {
    return jdbc.sql(
            "select id, title, recruiter_account_id from job_postings"
                + " where company_id = cast(:company as uuid)"
                + " or (company_id is null and recruiter_account_id = any(cast(:owners as uuid[])))")
        .param("company", companyId == null ? null : companyId.toString())
        .param("owners", owners.stream().map(AccountId::value).toArray(UUID[]::new))
        .query(
            (rows, n) ->
                new CompanyPosting(
                    rows.getObject("id", UUID.class),
                    rows.getString("title"),
                    new AccountId(rows.getObject("recruiter_account_id", UUID.class))))
        .list();
  }
}
