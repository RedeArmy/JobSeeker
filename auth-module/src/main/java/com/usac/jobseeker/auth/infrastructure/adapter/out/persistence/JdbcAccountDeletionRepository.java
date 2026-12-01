package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.auth.application.support.AccountDeletionStorePort;
import com.usac.jobseeker.auth.domain.model.DeletionStatus;
import com.usac.jobseeker.auth.domain.model.IdentityStatus;
import com.usac.jobseeker.common.application.account.AccountChangeObserver;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Adaptador JDBC del ciclo de eliminación (tdd/account-lifecycle.md §4). Cada transición es un
 * `UPDATE` condicionado al estado de partida (ADR-0032): dos peticiones, o una cancelación y el
 * lote, no pueden pasar las dos. Toda transición avisa al observador, porque la resolución de la
 * cuenta en memoria debe dejar de verla activa (o volver a verla) en el acto.
 */
public class JdbcAccountDeletionRepository implements AccountDeletionStorePort {

  private static final String ID = "id";
  private static final String NOW = "now";

  private final JdbcClient jdbc;
  private final AccountChangeObserver observer;

  public JdbcAccountDeletionRepository(JdbcClient jdbc, AccountChangeObserver observer) {
    this.jdbc = jdbc;
    this.observer = observer;
  }

  @Override
  public boolean markPendingDeletion(AccountId account, Instant requestedAt, Instant scheduledAt) {
    return changed(
        account,
        jdbc.sql(
                "update accounts set deletion_status = 'PENDING_DELETION',"
                    + " deletion_requested_at = :requestedAt,"
                    + " scheduled_anonymization_at = :scheduledAt"
                    + " where id = :id and deletion_status = 'ACTIVE'")
            .param(ID, account.value())
            .param("requestedAt", utc(requestedAt))
            .param("scheduledAt", utc(scheduledAt))
            .update());
  }

  // El plazo se compara en la base, en la misma sentencia: no hay ventana entre comprobar y
  // cambiar en la que el lote pueda colarse.
  @Override
  public boolean cancelPendingDeletion(AccountId account, Instant now) {
    return changed(
        account,
        jdbc.sql(
                "update accounts set deletion_status = 'ACTIVE', deletion_requested_at = null,"
                    + " scheduled_anonymization_at = null"
                    + " where id = :id and deletion_status = 'PENDING_DELETION'"
                    + " and scheduled_anonymization_at > :now")
            .param(ID, account.value())
            .param(NOW, utc(now))
            .update());
  }

  // idx_accounts_scheduled_anonymization (parcial, solo pendientes) sirve el filtro y el orden.
  @Override
  public List<AccountId> findExpiredDeletions(Instant now, int limit) {
    return jdbc.sql(
            "select id from accounts where deletion_status = 'PENDING_DELETION'"
                + " and scheduled_anonymization_at <= :now"
                + " order by scheduled_anonymization_at, id limit :limit")
        .param(NOW, utc(now))
        .param("limit", limit)
        .query((rows, n) -> new AccountId(rows.getObject(ID, UUID.class)))
        .list();
  }

  // BR-DATA-05: el correo guardado y las preferencias son datos personales y se borran con la
  // marca, en la misma transacción. La entrega y el aviso se conservan, sin dirección (ADR-0022).
  @Override
  public boolean markAnonymized(AccountId account, Instant now) {
    boolean marked =
        changed(
            account,
            jdbc.sql(
                    "update accounts set deletion_status = 'ANONYMIZED', anonymized_at = :now"
                        + " where id = :id and deletion_status = 'PENDING_DELETION'"
                        + " and scheduled_anonymization_at <= :now")
                .param(ID, account.value())
                .param(NOW, utc(now))
                .update());
    if (marked) {
      jdbc.sql("delete from account_contacts where account_id = :id")
          .param(ID, account.value())
          .update();
      jdbc.sql("delete from notification_preferences where account_id = :id")
          .param(ID, account.value())
          .update();
    }
    return marked;
  }

  // La misma condición que `ErasureState.identityGone()`, en SQL: sin 2xx registrado y sin que el
  // webhook haya dicho que la identidad ya no existe.
  @Override
  public List<AccountId> findPendingErasures(int limit) {
    return jdbc.sql(
            "select id from accounts where deletion_status = 'ANONYMIZED'"
                + " and identity_erased_at is null and identity_status <> 'DELETED'"
                + " order by anonymized_at, id limit :limit")
        .param("limit", limit)
        .query((rows, n) -> new AccountId(rows.getObject(ID, UUID.class)))
        .list();
  }

  @Override
  public PendingErasures pendingErasures() {
    return jdbc.sql(
            "select count(*) as pending, min(anonymized_at) as oldest from accounts"
                + " where deletion_status = 'ANONYMIZED' and identity_erased_at is null"
                + " and identity_status <> 'DELETED'")
        .query(
            (rows, n) -> {
              OffsetDateTime oldest = rows.getObject("oldest", OffsetDateTime.class);
              return new PendingErasures(
                  rows.getLong("pending"), oldest == null ? null : oldest.toInstant());
            })
        .single();
  }

  @Override
  public Optional<ErasureState> erasureState(AccountId account) {
    return jdbc.sql(
            "select deletion_status, identity_status, identity_erased_at from accounts"
                + " where id = :id")
        .param(ID, account.value())
        .query(
            (rows, n) -> {
              OffsetDateTime erased = rows.getObject("identity_erased_at", OffsetDateTime.class);
              return new ErasureState(
                  DeletionStatus.valueOf(rows.getString("deletion_status")),
                  IdentityStatus.valueOf(rows.getString("identity_status")),
                  erased == null ? null : erased.toInstant());
            })
        .optional();
  }

  @Override
  public void markIdentityErased(AccountId account, Instant now) {
    jdbc.sql(
            "update accounts set identity_erased_at = :now"
                + " where id = :id and identity_erased_at is null")
        .param(ID, account.value())
        .param(NOW, utc(now))
        .update();
  }

  private boolean changed(AccountId account, int rows) {
    boolean changed = rows == 1;
    if (changed) {
      observer.accountChanged(account);
    }
    return changed;
  }

  private static OffsetDateTime utc(Instant instant) {
    return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
  }
}
