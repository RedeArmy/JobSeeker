package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.auth.application.support.AccountContactStorePort;
import com.usac.jobseeker.auth.domain.model.ContactEmail;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Adaptador JDBC de `account_contacts` (ADR-0032, ADR-0022). */
public class JdbcAccountContactRepository implements AccountContactStorePort {

  private static final String ACCOUNT = "account";

  private final JdbcClient jdbc;

  public JdbcAccountContactRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  // Una sola sentencia: el `where` del `do update` es lo que descarta una fuente más vieja o igual,
  // sin leer antes (dos escritores a la vez no pueden pisarse).
  @Override
  public boolean saveIfNewer(
      AccountId account, ContactEmail email, boolean verified, Instant occurredAt) {
    return jdbc.sql(
                "insert into account_contacts (account_id, email, email_verified,"
                    + " source_occurred_at, updated_at)"
                    + " values (:account, :email, :verified, :at, now())"
                    + " on conflict (account_id) do update set email = excluded.email,"
                    + " email_verified = excluded.email_verified,"
                    + " source_occurred_at = excluded.source_occurred_at,"
                    + " updated_at = excluded.updated_at"
                    + " where account_contacts.source_occurred_at < excluded.source_occurred_at")
            .param(ACCOUNT, account.value())
            .param("email", email.value())
            .param("verified", verified)
            .param("at", OffsetDateTime.ofInstant(occurredAt, ZoneOffset.UTC))
            .update()
        == 1;
  }

  @Override
  public Optional<Contact> find(AccountId account) {
    return jdbc.sql(
            "select email, email_verified, source_occurred_at from account_contacts"
                + " where account_id = :account")
        .param(ACCOUNT, account.value())
        .query(
            (rows, n) ->
                new Contact(
                    new ContactEmail(rows.getString("email")),
                    rows.getBoolean("email_verified"),
                    rows.getObject("source_occurred_at", OffsetDateTime.class).toInstant()))
        .optional();
  }
}
