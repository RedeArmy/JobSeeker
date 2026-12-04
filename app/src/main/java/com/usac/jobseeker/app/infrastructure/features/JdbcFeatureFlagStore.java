package com.usac.jobseeker.app.infrastructure.features;

import com.usac.jobseeker.common.application.features.FeatureFlagState;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Las banderas en `feature_flags` y `feature_flag_accounts` (ADR-0033, ADR-0032). */
class JdbcFeatureFlagStore implements FeatureFlagStore {

  private static final String NAME = "name";
  private static final String ACCOUNT = "account";

  private final JdbcClient jdbc;

  JdbcFeatureFlagStore(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  // Dos lecturas constantes y se cruzan en memoria: son pocas filas y se leen cada pocos segundos.
  @Override
  public Map<String, Flag> loadAll() {
    Map<String, Set<UUID>> pilots = new HashMap<>();
    jdbc.sql("select flag_name, account_id from feature_flag_accounts")
        .query(
            (rows, n) ->
                pilots
                    .computeIfAbsent(rows.getString("flag_name"), k -> new HashSet<>())
                    .add(rows.getObject("account_id", UUID.class)))
        .list();
    Map<String, Flag> flags = new HashMap<>();
    jdbc.sql("select name, state, description, updated_at from feature_flags")
        .query(
            (rows, n) -> {
              String name = rows.getString(NAME);
              return flags.put(
                  name,
                  new Flag(
                      name,
                      FeatureFlagState.valueOf(rows.getString("state")),
                      rows.getString("description"),
                      pilots.getOrDefault(name, Set.of()),
                      rows.getObject("updated_at", OffsetDateTime.class).toInstant()));
            })
        .list();
    return flags;
  }

  @Override
  public boolean setState(String name, FeatureFlagState state) {
    return jdbc.sql(
                "update feature_flags set state = :state, updated_at = now()"
                    + " where name = :name and state <> :state")
            .param("state", state.name())
            .param(NAME, name)
            .update()
        == 1;
  }

  // Solo si la bandera existe: una cuenta en la lista de una bandera inexistente sería basura.
  @Override
  public boolean addAccount(String name, UUID account) {
    return jdbc.sql(
                "insert into feature_flag_accounts (flag_name, account_id)"
                    + " select name, :account from feature_flags where name = :name"
                    + " on conflict (flag_name, account_id) do nothing")
            .param(ACCOUNT, account)
            .param(NAME, name)
            .update()
        == 1;
  }

  @Override
  public boolean removeAccount(String name, UUID account) {
    return jdbc.sql(
                "delete from feature_flag_accounts where flag_name = :name and account_id = :account")
            .param(NAME, name)
            .param(ACCOUNT, account)
            .update()
        == 1;
  }
}
