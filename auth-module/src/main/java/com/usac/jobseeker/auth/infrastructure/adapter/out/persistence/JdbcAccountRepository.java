package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.auth.application.usecase.enablerecruitercapability.RecruiterCapabilityStorePort;
import com.usac.jobseeker.auth.application.usecase.getmyaccount.MyAccountPort;
import com.usac.jobseeker.auth.application.usecase.provisionaccount.AccountProvisioningPort;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ActorLookupPort;
import com.usac.jobseeker.auth.domain.model.Account;
import com.usac.jobseeker.auth.domain.model.DeletionStatus;
import com.usac.jobseeker.auth.domain.model.IdentityStatus;
import com.usac.jobseeker.common.application.account.AccountChangeObserver;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.Capability;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Adaptador JDBC de la tabla `accounts` (data-model.md §4.1); implementa los puertos de los dos
 * casos de uso.
 */
public class JdbcAccountRepository
    implements AccountProvisioningPort,
        ActorLookupPort,
        MyAccountPort,
        RecruiterCapabilityStorePort {

  private final JdbcClient jdbc;
  private final AccountChangeObserver observer;

  public JdbcAccountRepository(JdbcClient jdbc) {
    this(jdbc, AccountChangeObserver.NONE);
  }

  public JdbcAccountRepository(JdbcClient jdbc, AccountChangeObserver observer) {
    this.jdbc = jdbc;
    this.observer = observer;
  }

  // ON CONFLICT DO NOTHING hace atómico el primer login: dos peticiones simultáneas de la misma
  // identidad no chocan ni crean dos filas; solo una ve `1` fila afectada.
  @Override
  public boolean insertIfAbsent(AccountId id, Set<Capability> capabilities) {
    int inserted =
        jdbc.sql(
                "insert into accounts (id, is_candidate_enabled, is_recruiter_enabled)"
                    + " values (:id, :candidate, :recruiter) on conflict (id) do nothing")
            .param("id", id.value())
            .param("candidate", capabilities.contains(Capability.CANDIDATE))
            .param("recruiter", capabilities.contains(Capability.RECRUITER))
            .update();
    boolean created = inserted == 1;
    if (created) {
      observer.accountChanged(id);
    }
    return created;
  }

  // BR-ACCT-09: una sola sentencia condicional; dos peticiones a la vez no la conceden dos veces.
  @Override
  public boolean enableRecruiter(AccountId id, Instant now) {
    boolean enabled =
        jdbc.sql(
                    "update accounts set is_recruiter_enabled = true, recruiter_requested_at = :now"
                        + " where id = :id and not is_recruiter_enabled and deletion_status = 'ACTIVE'"
                        + " and identity_status <> 'DELETED'")
                .param("id", id.value())
                .param("now", now.atOffset(ZoneOffset.UTC))
                .update()
            == 1;
    if (enabled) {
      observer.accountChanged(id);
    }
    return enabled;
  }

  @Override
  public Optional<Account> findById(AccountId id) {
    return Optional.ofNullable(findAllById(java.util.List.of(id)).get(id));
  }

  // Una sola consulta para varias cuentas (TD-039); la individual es el caso de una.
  @Override
  public java.util.Map<AccountId, Account> findAllById(java.util.Collection<AccountId> ids) {
    if (ids.isEmpty()) {
      return java.util.Map.of();
    }
    java.util.Map<AccountId, Account> found = new java.util.HashMap<>();
    jdbc.sql(
            "select id, is_candidate_enabled, is_recruiter_enabled, deletion_status, identity_status"
                + " from accounts where id = any(:ids)")
        .param("ids", ids.stream().map(AccountId::value).toArray(java.util.UUID[]::new))
        .query(
            (rows, n) -> {
              Set<Capability> capabilities = EnumSet.noneOf(Capability.class);
              if (rows.getBoolean("is_candidate_enabled")) {
                capabilities.add(Capability.CANDIDATE);
              }
              if (rows.getBoolean("is_recruiter_enabled")) {
                capabilities.add(Capability.RECRUITER);
              }
              AccountId id = new AccountId(rows.getObject("id", java.util.UUID.class));
              found.put(
                  id,
                  new Account(
                      id,
                      capabilities,
                      DeletionStatus.valueOf(rows.getString("deletion_status")),
                      IdentityStatus.valueOf(rows.getString("identity_status"))));
              return id;
            })
        .list();
    return found;
  }
}
