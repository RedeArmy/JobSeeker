package com.usac.jobseeker.ats.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.ats.application.usecase.getcompanyprocesses.CompanyProcessStorePort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Collection;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Adaptador JDBC de las restricciones por proceso (ADR-0032). */
public class JdbcCompanyProcessRepository implements CompanyProcessStorePort {

  private final JdbcClient jdbc;

  public JdbcCompanyProcessRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Set<AccountId> activeCandidates(Collection<UUID> jobPostingIds) {
    return accounts(
        jdbc.sql(
                "select candidate_account_id from applications"
                    + " where job_posting_id = any(cast(:postings as uuid[])) and status = 'ACTIVE'")
            .param("postings", jobPostingIds.toArray(UUID[]::new)));
  }

  @Override
  public Set<AccountId> candidatesOf(UUID jobPostingId) {
    return accounts(
        jdbc.sql("select candidate_account_id from applications where job_posting_id = :posting")
            .param("posting", jobPostingId));
  }

  @Override
  public Set<AccountId> candidatesAmong(Collection<UUID> jobPostingIds, Set<AccountId> among) {
    return accounts(
        jdbc.sql(
                "select candidate_account_id from applications"
                    + " where job_posting_id = any(cast(:postings as uuid[]))"
                    + " and candidate_account_id = any(cast(:among as uuid[]))")
            .param("postings", jobPostingIds.toArray(UUID[]::new))
            .param("among", among.stream().map(AccountId::value).toArray(UUID[]::new)));
  }

  private static Set<AccountId> accounts(JdbcClient.StatementSpec statement) {
    return Set.copyOf(
        statement
            .query((rows, n) -> new AccountId(rows.getObject("candidate_account_id", UUID.class)))
            .list());
  }
}
