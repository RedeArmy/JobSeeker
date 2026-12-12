package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.auth.application.support.VerificationBasisStorePort;
import com.usac.jobseeker.auth.application.usecase.getrecruiterbadge.RecruiterBadgeReadPort;
import com.usac.jobseeker.auth.domain.model.VerificationBasis;
import com.usac.jobseeker.auth.domain.model.VerificationKind;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterBadge;
import com.usac.jobseeker.common.domain.model.VerificationMethod;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Adaptador JDBC de `recruiter_verifications` y de los avales (ADR-0032). El SQL es constante. La
 * insignia se calcula en la misma consulta que lee el estado, para que nunca se pueda mostrar una
 * insignia de una cuenta que ya no está verificada.
 */
public class JdbcVerificationBasisRepository
    implements VerificationBasisStorePort, RecruiterBadgeReadPort {

  private static final String ACCOUNT = "account";
  private static final String NOW = "now";
  private static final String COLUMNS =
      "account_id, kind, method, company_id, decided_by, endorsed_by, needs_review, verified_at";

  private final JdbcClient jdbc;

  public JdbcVerificationBasisRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<VerificationBasis> find(AccountId account) {
    return jdbc.sql(
            "select " + COLUMNS + " from recruiter_verifications where account_id = :account")
        .param(ACCOUNT, account.value())
        .query((rows, n) -> basis(rows))
        .optional();
  }

  @Override
  public Map<AccountId, VerificationBasis> findAll(Collection<AccountId> accounts) {
    Map<AccountId, VerificationBasis> found = new HashMap<>();
    if (accounts.isEmpty()) {
      return found;
    }
    jdbc.sql(
            "select " + COLUMNS + " from recruiter_verifications where account_id = any(:accounts)")
        .param("accounts", accounts.stream().map(AccountId::value).toArray(UUID[]::new))
        .query(
            (rows, n) -> {
              VerificationBasis b = basis(rows);
              found.put(b.account(), b);
              return b;
            })
        .list();
    return found;
  }

  @Override
  public void upsert(VerificationBasis b) {
    jdbc.sql(
            "insert into recruiter_verifications (account_id, kind, method, company_id,"
                + " decided_by, endorsed_by, needs_review, verified_at) values (:account, :kind,"
                + " :method, :company, :decided, :endorsed, :review, :at)"
                + " on conflict (account_id) do update set kind = excluded.kind,"
                + " method = excluded.method, company_id = excluded.company_id,"
                + " decided_by = excluded.decided_by, endorsed_by = excluded.endorsed_by,"
                + " needs_review = excluded.needs_review, verified_at = excluded.verified_at")
        .param(ACCOUNT, b.account().value())
        .param("kind", b.kind().name())
        .param("method", b.method().name())
        .param("company", b.companyId())
        .param("decided", b.decidedBy() == null ? null : b.decidedBy().value())
        .param("endorsed", b.endorsedBy() == null ? null : b.endorsedBy().value())
        .param("review", b.needsReview())
        .param("at", Timestamp.from(b.verifiedAt()))
        .update();
  }

  @Override
  public void remove(AccountId account, Instant now) {
    jdbc.sql("delete from recruiter_verifications where account_id = :account")
        .param(ACCOUNT, account.value())
        .update();
    jdbc.sql(
            "update recruiter_endorsements set status = 'REVOKED', revoked_at = :now"
                + " where endorsed_account_id = :account and status = 'ACTIVE'")
        .param(ACCOUNT, account.value())
        .param(NOW, Timestamp.from(now))
        .update();
  }

  @Override
  public void markNeedsReview(AccountId account) {
    jdbc.sql("update recruiter_verifications set needs_review = true where account_id = :account")
        .param(ACCOUNT, account.value())
        .update();
  }

  @Override
  public int revokeEndorsementsGivenBy(AccountId endorser, Instant now) {
    jdbc.sql(
            "update recruiter_verifications set needs_review = true where account_id in"
                + " (select endorsed_account_id from recruiter_endorsements"
                + " where endorser_account_id = :account and status = 'ACTIVE')")
        .param(ACCOUNT, endorser.value())
        .update();
    return jdbc.sql(
            "update recruiter_endorsements set status = 'REVOKED', revoked_at = :now"
                + " where endorser_account_id = :account and status = 'ACTIVE'")
        .param(ACCOUNT, endorser.value())
        .param(NOW, Timestamp.from(now))
        .update();
  }

  // Una cuenta VERIFIED sin fila es anterior a las vías nuevas: se lee como de empresa por un
  // operador. Una que no está verificada o no puede actuar no tiene insignia.
  @Override
  public Map<AccountId, RecruiterBadge> badgesOf(Collection<AccountId> accounts) {
    Map<AccountId, RecruiterBadge> badges = new HashMap<>();
    if (accounts.isEmpty()) {
      return badges;
    }
    jdbc.sql(
            "select a.id, a.recruiter_verification, v.kind from accounts a"
                + " left join recruiter_verifications v on v.account_id = a.id"
                + " where a.id = any(:accounts) and a.is_recruiter_enabled"
                + " and a.deletion_status = 'ACTIVE' and a.identity_status <> 'DELETED'")
        .param("accounts", accounts.stream().map(AccountId::value).toArray(UUID[]::new))
        .query(
            (rows, n) -> {
              AccountId id = new AccountId(rows.getObject("id", UUID.class));
              badges.put(
                  id, badge(rows.getString("recruiter_verification"), rows.getString("kind")));
              return id;
            })
        .list();
    return badges;
  }

  private static RecruiterBadge badge(String verification, String kind) {
    if (!"VERIFIED".equals(verification)) {
      return RecruiterBadge.NONE;
    }
    return kind == null ? RecruiterBadge.COMPANY : VerificationKind.valueOf(kind).badge();
  }

  private static VerificationBasis basis(ResultSet rows) throws SQLException {
    UUID decided = rows.getObject("decided_by", UUID.class);
    UUID endorsed = rows.getObject("endorsed_by", UUID.class);
    return new VerificationBasis(
        new AccountId(rows.getObject("account_id", UUID.class)),
        VerificationKind.valueOf(rows.getString("kind")),
        VerificationMethod.valueOf(rows.getString("method")),
        rows.getObject("company_id", UUID.class),
        decided == null ? null : new AccountId(decided),
        endorsed == null ? null : new AccountId(endorsed),
        rows.getBoolean("needs_review"),
        rows.getObject("verified_at", OffsetDateTime.class).toInstant());
  }
}
