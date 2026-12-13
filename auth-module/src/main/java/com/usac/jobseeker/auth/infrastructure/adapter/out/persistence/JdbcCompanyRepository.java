package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.auth.application.support.CompanyStorePort;
import com.usac.jobseeker.auth.application.support.NoticeStorePort;
import com.usac.jobseeker.auth.domain.event.AccountNoticeCreated;
import com.usac.jobseeker.auth.domain.model.CompanyMembership;
import com.usac.jobseeker.auth.domain.model.CompanyNameKey;
import com.usac.jobseeker.auth.domain.model.NoticeType;
import com.usac.jobseeker.auth.domain.model.RecruiterBackup;
import com.usac.jobseeker.common.application.outbox.DomainEventPublisherPort;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Adaptador JDBC de empresas, pertenencias, respaldos y avisos (tdd/company-backup.md §1). SQL
 * constante y solo valores como parámetros (ADR-0032); las reglas de unicidad las imponen los
 * índices parciales, no una lectura previa.
 */
public class JdbcCompanyRepository implements CompanyStorePort, NoticeStorePort {

  private static final String ACCOUNT = "account";
  private static final String OWNER = "owner";
  private static final String BACKUP = "backup";
  private static final String NOW = "now";
  private static final String COMPANY = "company";
  private static final String NAME = "name";
  private static final String LIMIT = "limit";
  private static final String MEMBERSHIPS =
      "select account_id, company_id, requested_name, status, requested_at"
          + " from company_memberships";
  private static final String BACKUPS =
      "select owner_account_id, backup_account_id, company_id, status from recruiter_backups";

  private final JdbcClient jdbc;
  private final DomainEventPublisherPort events;

  public JdbcCompanyRepository(JdbcClient jdbc, DomainEventPublisherPort events) {
    this.jdbc = jdbc;
    this.events = events;
  }

  // ---- pertenencias ----

  @Override
  public Optional<CompanyMembership> liveMembership(AccountId account) {
    return jdbc.sql(
            MEMBERSHIPS + " where account_id = :account and status in ('PENDING', 'ACTIVE')")
        .param(ACCOUNT, account.value())
        .query((rows, n) -> membershipOf(rows))
        .optional();
  }

  // El índice parcial `uq_cm_live` decide: de dos solicitudes a la vez solo entra una.
  @Override
  public boolean requestMembership(AccountId account, String companyName, Instant now) {
    return jdbc.sql(
                "insert into company_memberships (id, account_id, requested_name, status,"
                    + " requested_at) values (gen_random_uuid(), :account, :name, 'PENDING', :now)"
                    + " on conflict (account_id) where status in ('PENDING', 'ACTIVE') do nothing")
            .param(ACCOUNT, account.value())
            .param(NAME, companyName)
            .param(NOW, utc(now))
            .update()
        == 1;
  }

  @Override
  public List<CompanyMembership> pendingRequests(int limit) {
    return jdbc.sql(
            MEMBERSHIPS + " where status = 'PENDING' order by requested_at, id limit :limit")
        .param(LIMIT, limit)
        .query((rows, n) -> membershipOf(rows))
        .list();
  }

  @Override
  public Optional<CompanyMembership> approve(AccountId account, Instant now) {
    Optional<CompanyMembership> pending =
        liveMembership(account).filter(m -> m.status() == CompanyMembership.Status.PENDING);
    if (pending.isEmpty()) {
      return Optional.empty();
    }
    String name = pending.get().companyName();
    // Crear o encontrar por nombre sin distinguir mayúsculas, con una carrera resuelta por el
    // índice.
    jdbc.sql(
            "insert into companies (id, name, created_at) values (gen_random_uuid(), :name, :now)"
                + " on conflict (lower(name)) do nothing")
        .param(NAME, name)
        .param(NOW, utc(now))
        .update();
    UUID company =
        jdbc.sql("select id from companies where lower(name) = lower(:name)")
            .param(NAME, name)
            .query(UUID.class)
            .single();
    // ADR-0035 D4: el nombre propio también se reconoce al detectar un empleo declarado. Si otro
    // nombre ya ocupa esa clave se respeta (la ocupó un operador a propósito).
    jdbc.sql(
            "insert into company_aliases (alias_key, company_id, alias, own_name, created_at)"
                + " values (:key, :company, :name, true, :now) on conflict (alias_key) do nothing")
        .param("key", CompanyNameKey.of(name))
        .param(COMPANY, company)
        .param(NAME, name)
        .param(NOW, utc(now))
        .update();
    int updated =
        jdbc.sql(
                "update company_memberships set status = 'ACTIVE', company_id = :company,"
                    + " decided_at = :now where account_id = :account and status = 'PENDING'")
            .param(COMPANY, company)
            .param(NOW, utc(now))
            .param(ACCOUNT, account.value())
            .update();
    return updated == 1 ? liveMembership(account) : Optional.empty();
  }

  @Override
  public boolean reject(AccountId account, Instant now) {
    return jdbc.sql(
                "update company_memberships set status = 'REJECTED', decided_at = :now"
                    + " where account_id = :account and status = 'PENDING'")
            .param(NOW, utc(now))
            .param(ACCOUNT, account.value())
            .update()
        == 1;
  }

  @Override
  public boolean end(AccountId account, Instant now) {
    return jdbc.sql(
                "update company_memberships set status = 'ENDED', ended_at = :now"
                    + " where account_id = :account and status in ('PENDING', 'ACTIVE')")
            .param(NOW, utc(now))
            .param(ACCOUNT, account.value())
            .update()
        == 1;
  }

  @Override
  public List<AccountId> activeMembers(UUID companyId) {
    return jdbc.sql(
            "select account_id from company_memberships where company_id = :company"
                + " and status = 'ACTIVE' order by requested_at, account_id")
        .param(COMPANY, companyId)
        .query((rows, n) -> new AccountId(rows.getObject("account_id", UUID.class)))
        .list();
  }

  // ---- respaldos ----

  @Override
  public Optional<RecruiterBackup> backupOf(AccountId owner) {
    return jdbc.sql(BACKUPS + " where owner_account_id = :owner")
        .param(OWNER, owner.value())
        .query((rows, n) -> backupOf(rows))
        .optional();
  }

  @Override
  public List<RecruiterBackup> backing(AccountId backup) {
    return jdbc.sql(BACKUPS + " where backup_account_id = :backup order by owner_account_id")
        .param(BACKUP, backup.value())
        .query((rows, n) -> backupOf(rows))
        .list();
  }

  @Override
  public void saveBackup(AccountId owner, AccountId backup, UUID companyId, Instant now) {
    jdbc.sql(
            "insert into recruiter_backups (owner_account_id, backup_account_id, company_id,"
                + " status, created_at) values (:owner, :backup, :company, 'PENDING', :now)"
                + " on conflict (owner_account_id) do update set backup_account_id ="
                + " excluded.backup_account_id, company_id = excluded.company_id,"
                + " status = 'PENDING', created_at = excluded.created_at, accepted_at = null")
        .param(OWNER, owner.value())
        .param(BACKUP, backup.value())
        .param(COMPANY, companyId)
        .param(NOW, utc(now))
        .update();
  }

  @Override
  public boolean acceptBackup(AccountId owner, AccountId backup, Instant now) {
    return jdbc.sql(
                "update recruiter_backups set status = 'ACCEPTED', accepted_at = :now"
                    + " where owner_account_id = :owner and backup_account_id = :backup"
                    + " and status = 'PENDING'")
            .param(NOW, utc(now))
            .param(OWNER, owner.value())
            .param(BACKUP, backup.value())
            .update()
        == 1;
  }

  @Override
  public boolean removeBackup(AccountId owner) {
    return jdbc.sql("delete from recruiter_backups where owner_account_id = :owner")
            .param(OWNER, owner.value())
            .update()
        == 1;
  }

  // ---- avisos ----

  // ADR-0022: el aviso y el evento que lo lleva al correo se escriben juntos, en la transacción de
  // quien avisa; si ésta se deshace no queda ni el aviso ni el correo pendiente. La carga lleva
  // solo identificadores.
  @Override
  public void add(AccountId account, NoticeType type, Instant at) {
    UUID noticeId = UUID.randomUUID();
    jdbc.sql(
            "insert into account_notices (id, account_id, notice_type, created_at)"
                + " values (:id, :account, :type, :now)")
        .param("id", noticeId)
        .param(ACCOUNT, account.value())
        .param("type", type.name())
        .param(NOW, utc(at))
        .update();
    events.publish(
        new OutboxEvent(
            UUID.randomUUID(),
            AccountNoticeCreated.AGGREGATE_TYPE,
            noticeId,
            at.toEpochMilli(),
            AccountNoticeCreated.EVENT_TYPE,
            OutboxEvent.FIRST_EVENT_VERSION,
            AccountNoticeCreated.payload(noticeId, account.value()),
            MDC.get("traceId")));
  }

  @Override
  public List<Notice> latest(AccountId account, int limit) {
    return jdbc.sql(
            "select notice_type, created_at, read_at is not null as read from account_notices"
                + " where account_id = :account order by created_at desc, id limit :limit")
        .param(ACCOUNT, account.value())
        .param(LIMIT, limit)
        .query(
            (rows, n) ->
                new Notice(
                    NoticeType.valueOf(rows.getString("notice_type")),
                    rows.getObject("created_at", OffsetDateTime.class).toInstant(),
                    rows.getBoolean("read")))
        .list();
  }

  @Override
  public long countUnread(AccountId account) {
    return jdbc.sql(
            "select count(*) from account_notices where account_id = :account and read_at is null")
        .param(ACCOUNT, account.value())
        .query(Long.class)
        .single();
  }

  @Override
  public boolean hasUnreadSince(AccountId account, NoticeType type, Instant since) {
    return jdbc.sql(
            "select exists (select 1 from account_notices where account_id = :account"
                + " and notice_type = :type and read_at is null and created_at >= :since)")
        .param(ACCOUNT, account.value())
        .param("type", type.name())
        .param("since", utc(since))
        .query(Boolean.class)
        .single();
  }

  @Override
  public void markAllRead(AccountId account, Instant at) {
    jdbc.sql(
            "update account_notices set read_at = :now"
                + " where account_id = :account and read_at is null")
        .param(NOW, utc(at))
        .param(ACCOUNT, account.value())
        .update();
  }

  // ---- filas ----

  private static CompanyMembership membershipOf(ResultSet rows) throws SQLException {
    return new CompanyMembership(
        new AccountId(rows.getObject("account_id", UUID.class)),
        rows.getObject("company_id", UUID.class),
        rows.getString("requested_name"),
        CompanyMembership.Status.valueOf(rows.getString("status")),
        rows.getObject("requested_at", OffsetDateTime.class).toInstant());
  }

  private static RecruiterBackup backupOf(ResultSet rows) throws SQLException {
    return new RecruiterBackup(
        new AccountId(rows.getObject("owner_account_id", UUID.class)),
        new AccountId(rows.getObject("backup_account_id", UUID.class)),
        rows.getObject("company_id", UUID.class),
        "ACCEPTED".equals(rows.getString("status")));
  }

  private static OffsetDateTime utc(Instant instant) {
    return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
  }
}
