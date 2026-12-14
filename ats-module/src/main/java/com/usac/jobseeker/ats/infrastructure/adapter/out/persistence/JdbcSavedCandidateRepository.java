package com.usac.jobseeker.ats.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.ats.application.support.SavedCandidateStorePort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Adaptador JDBC de `saved_candidates` (ADR-0032). */
public class JdbcSavedCandidateRepository implements SavedCandidateStorePort {

  private static final String RECRUITER = "recruiter";

  private final JdbcClient jdbc;

  public JdbcSavedCandidateRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Saved save(Saved saved, AccountId recruiter) {
    jdbc.sql(
            "insert into saved_candidates (id, recruiter_account_id, candidate_account_id,"
                + " created_at) values (:id, :recruiter, :candidate, :at) on conflict do nothing")
        .param("id", saved.id())
        .param(RECRUITER, recruiter.value())
        .param("candidate", saved.candidate().value())
        .param("at", OffsetDateTime.ofInstant(saved.savedAt(), ZoneOffset.UTC))
        .update();
    return jdbc.sql(
            "select id, candidate_account_id, created_at from saved_candidates"
                + " where recruiter_account_id = :recruiter and candidate_account_id = :candidate")
        .param(RECRUITER, recruiter.value())
        .param("candidate", saved.candidate().value())
        .query(JdbcSavedCandidateRepository::row)
        .single();
  }

  @Override
  public int count(AccountId recruiter) {
    return jdbc.sql("select count(*) from saved_candidates where recruiter_account_id = :recruiter")
        .param(RECRUITER, recruiter.value())
        .query(Integer.class)
        .single();
  }

  @Override
  public List<Saved> list(AccountId recruiter) {
    return jdbc.sql(
            "select id, candidate_account_id, created_at from saved_candidates"
                + " where recruiter_account_id = :recruiter order by created_at desc, id")
        .param(RECRUITER, recruiter.value())
        .query(JdbcSavedCandidateRepository::row)
        .list();
  }

  @Override
  public Optional<Saved> find(AccountId recruiter, UUID id) {
    return jdbc.sql(
            "select id, candidate_account_id, created_at from saved_candidates"
                + " where recruiter_account_id = :recruiter and id = :id")
        .param(RECRUITER, recruiter.value())
        .param("id", id)
        .query(JdbcSavedCandidateRepository::row)
        .optional();
  }

  @Override
  public boolean delete(AccountId recruiter, UUID id) {
    return jdbc.sql(
                "delete from saved_candidates where recruiter_account_id = :recruiter and id = :id")
            .param(RECRUITER, recruiter.value())
            .param("id", id)
            .update()
        == 1;
  }

  @Override
  public int eraseOf(AccountId account) {
    return jdbc.sql(
            "delete from saved_candidates where recruiter_account_id = :account"
                + " or candidate_account_id = :account")
        .param("account", account.value())
        .update();
  }

  private static Saved row(ResultSet rows, int n) throws SQLException {
    return new Saved(
        rows.getObject("id", UUID.class),
        new AccountId(rows.getObject("candidate_account_id", UUID.class)),
        rows.getObject("created_at", OffsetDateTime.class).toInstant());
  }
}
