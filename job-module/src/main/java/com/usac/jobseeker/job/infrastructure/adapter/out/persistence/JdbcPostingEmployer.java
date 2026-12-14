package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.getpostingemployer.GetPostingEmployerUseCase;
import com.usac.jobseeker.job.application.usecase.getpostingemployer.PostingEmployer;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Una sola lectura sin reglas: el adaptador cumple el caso de uso (ADR-0032). */
public class JdbcPostingEmployer implements GetPostingEmployerUseCase {

  private final JdbcClient jdbc;

  public JdbcPostingEmployer(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Optional<PostingEmployer> execute(UUID jobPostingId) {
    return jdbc.sql(
            "select title, recruiter_account_id, company_id from job_postings where id = :id")
        .param("id", jobPostingId)
        .query(
            (rows, n) ->
                new PostingEmployer(
                    rows.getString("title"),
                    new AccountId(rows.getObject("recruiter_account_id", UUID.class)),
                    rows.getObject("company_id", UUID.class)))
        .optional();
  }
}
