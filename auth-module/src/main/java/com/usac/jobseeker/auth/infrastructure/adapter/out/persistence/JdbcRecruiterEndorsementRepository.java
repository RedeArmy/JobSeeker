package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.auth.application.support.RecruiterEndorsementStorePort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.sql.Timestamp;
import java.time.Instant;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Adaptador JDBC de `recruiter_endorsements` (ADR-0032). */
public class JdbcRecruiterEndorsementRepository implements RecruiterEndorsementStorePort {

  private static final String ENDORSER = "endorser";
  private static final String ENDORSED = "endorsed";
  private static final String NOW = "now";

  private final JdbcClient jdbc;

  public JdbcRecruiterEndorsementRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void lockEndorser(AccountId endorser) {
    jdbc.sql("select pg_advisory_xact_lock(hashtextextended(:key, 0))")
        .param("key", "recruiter_endorsements:" + endorser.value())
        .query()
        .singleValue();
  }

  @Override
  public long countActiveGivenBy(AccountId endorser) {
    return jdbc.sql(
            "select count(*) from recruiter_endorsements where endorser_account_id = :endorser"
                + " and status = 'ACTIVE'")
        .param(ENDORSER, endorser.value())
        .query(Long.class)
        .single();
  }

  @Override
  public void activate(AccountId endorser, AccountId endorsed, Instant now) {
    jdbc.sql(
            "insert into recruiter_endorsements (endorser_account_id, endorsed_account_id, status,"
                + " created_at) values (:endorser, :endorsed, 'ACTIVE', :now)"
                + " on conflict (endorser_account_id, endorsed_account_id) do update set"
                + " status = 'ACTIVE', created_at = excluded.created_at, revoked_at = null")
        .param(ENDORSER, endorser.value())
        .param(ENDORSED, endorsed.value())
        .param(NOW, Timestamp.from(now))
        .update();
  }

  @Override
  public boolean revoke(AccountId endorser, AccountId endorsed, Instant now) {
    return jdbc.sql(
                "update recruiter_endorsements set status = 'REVOKED', revoked_at = :now"
                    + " where endorser_account_id = :endorser and endorsed_account_id = :endorsed"
                    + " and status = 'ACTIVE'")
            .param(ENDORSER, endorser.value())
            .param(ENDORSED, endorsed.value())
            .param(NOW, Timestamp.from(now))
            .update()
        == 1;
  }
}
