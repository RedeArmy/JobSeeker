package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.support.ExperienceProposalStorePort;
import com.usac.jobseeker.cv.domain.model.ExperienceProposal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Adaptador JDBC de `experience_proposals` (ADR-0032). */
public class JdbcExperienceProposalRepository implements ExperienceProposalStorePort {

  private static final String ACCOUNT = "account";

  private final JdbcClient jdbc;

  public JdbcExperienceProposalRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public void insertIfAbsent(ExperienceProposal p, Instant now) {
    jdbc.sql(
            "insert into experience_proposals (id, account_id, application_id, title, company,"
                + " description, start_date, status, created_at) values (:id, :account,"
                + " :application, :title, :company, :description, :start, 'PENDING', :now)"
                + " on conflict (application_id) do nothing")
        .param("id", p.id())
        .param(ACCOUNT, p.account().value())
        .param("application", p.applicationId())
        .param("title", p.title())
        .param("company", p.company())
        .param("description", p.description())
        .param("start", p.startDate())
        .param("now", OffsetDateTime.ofInstant(now, ZoneOffset.UTC))
        .update();
  }

  @Override
  public List<ExperienceProposal> pending(AccountId account) {
    return jdbc.sql(
            "select id, account_id, application_id, title, company, description, start_date"
                + " from experience_proposals where account_id = :account and status = 'PENDING'"
                + " order by created_at, id")
        .param(ACCOUNT, account.value())
        .query(JdbcExperienceProposalRepository::row)
        .list();
  }

  @Override
  public Optional<ExperienceProposal> findPending(AccountId account, UUID id) {
    return pending(account).stream().filter(p -> p.id().equals(id)).findFirst();
  }

  @Override
  public boolean decide(UUID id, boolean accepted, Instant now) {
    return jdbc.sql(
                "update experience_proposals set status = :status, decided_at = :now"
                    + " where id = :id and status = 'PENDING'")
            .param("status", accepted ? "CONFIRMED" : "DISMISSED")
            .param("now", OffsetDateTime.ofInstant(now, ZoneOffset.UTC))
            .param("id", id)
            .update()
        == 1;
  }

  @Override
  public void deletePending(UUID applicationId) {
    jdbc.sql(
            "delete from experience_proposals where application_id = :application"
                + " and status = 'PENDING'")
        .param("application", applicationId)
        .update();
  }

  private static ExperienceProposal row(ResultSet rows, int n) throws SQLException {
    return new ExperienceProposal(
        rows.getObject("id", UUID.class),
        new AccountId(rows.getObject("account_id", UUID.class)),
        rows.getObject("application_id", UUID.class),
        rows.getString("title"),
        rows.getString("company"),
        rows.getString("description"),
        rows.getObject("start_date", LocalDate.class));
  }
}
