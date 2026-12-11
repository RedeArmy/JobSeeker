package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.auth.application.support.RecruiterEmailChallengeStorePort;
import com.usac.jobseeker.auth.domain.model.RecruiterEmailChallenge;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Adaptador JDBC de `recruiter_email_challenges` (ADR-0032). La dirección solo existe mientras el
 * desafío está pendiente y sin enviar: toda salida de ese estado la deja en nulo en la **misma
 * sentencia**, así no hay un instante con la dirección en una fila terminada.
 */
public class JdbcRecruiterEmailChallengeRepository implements RecruiterEmailChallengeStorePort {

  private static final String ID = "id";
  private static final String ACCOUNT = "account";
  private static final String NOW = "now";

  private final JdbcClient jdbc;

  public JdbcRecruiterEmailChallengeRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<RecruiterEmailChallenge> findById(UUID id) {
    return jdbc.sql(
            "select id, account_id, company_id, email_address, status, sent_at, created_at,"
                + " expires_at from recruiter_email_challenges where id = :id")
        .param(ID, id)
        .query(
            (rows, n) -> {
              OffsetDateTime sent = rows.getObject("sent_at", OffsetDateTime.class);
              return new RecruiterEmailChallenge(
                  rows.getObject("id", UUID.class),
                  new AccountId(rows.getObject("account_id", UUID.class)),
                  rows.getObject("company_id", UUID.class),
                  rows.getString("email_address"),
                  RecruiterEmailChallenge.Status.valueOf(rows.getString("status")),
                  sent == null ? null : sent.toInstant(),
                  rows.getObject("created_at", OffsetDateTime.class).toInstant(),
                  rows.getObject("expires_at", OffsetDateTime.class).toInstant());
            })
        .optional();
  }

  @Override
  public void replacePending(RecruiterEmailChallenge challenge, Instant now) {
    jdbc.sql(
            "update recruiter_email_challenges set status = 'SUPERSEDED', email_address = null"
                + " where account_id = :account and status = 'PENDING'")
        .param(ACCOUNT, challenge.account().value())
        .update();
    jdbc.sql(
            "insert into recruiter_email_challenges (id, account_id, company_id, email_address,"
                + " status, created_at, expires_at) values (:id, :account, :company, :address,"
                + " 'PENDING', :created, :expires)")
        .param(ID, challenge.id())
        .param(ACCOUNT, challenge.account().value())
        .param("company", challenge.companyId())
        .param("address", challenge.address())
        .param("created", Timestamp.from(challenge.createdAt()))
        .param("expires", Timestamp.from(challenge.expiresAt()))
        .update();
  }

  @Override
  public long countCreatedSince(AccountId account, Instant since) {
    return jdbc.sql(
            "select count(*) from recruiter_email_challenges where account_id = :account"
                + " and created_at >= :since")
        .param(ACCOUNT, account.value())
        .param("since", Timestamp.from(since))
        .query(Long.class)
        .single();
  }

  @Override
  public boolean markSent(UUID id, Instant now) {
    return jdbc.sql(
                "update recruiter_email_challenges set sent_at = :now, email_address = null"
                    + " where id = :id and status = 'PENDING' and sent_at is null")
            .param(ID, id)
            .param(NOW, Timestamp.from(now))
            .update()
        == 1;
  }

  @Override
  public boolean markConfirmed(UUID id) {
    return jdbc.sql(
                "update recruiter_email_challenges set status = 'CONFIRMED', email_address = null"
                    + " where id = :id and status = 'PENDING'")
            .param(ID, id)
            .update()
        == 1;
  }

  @Override
  public int expireDue(Instant now, int limit) {
    return jdbc.sql(
            "update recruiter_email_challenges set status = 'EXPIRED', email_address = null"
                + " where id in (select id from recruiter_email_challenges where status = 'PENDING'"
                + " and expires_at <= :now order by expires_at limit :limit for update skip locked)")
        .param(NOW, Timestamp.from(now))
        .param("limit", limit)
        .update();
  }
}
