package com.usac.jobseeker.app.infrastructure.export;

import com.usac.jobseeker.auth.application.usecase.exportmydata.PersonalDataPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Map;
import java.util.Objects;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Del registro de auditoría, que es de `app`, las acciones que la propia persona hizo (REQ-C-05).
 * No incluye sobre quién recaen: son identificadores de otras cosas o de otras personas.
 */
@Component
public class AuditPersonalData implements PersonalDataPort {

  private static final String MY_ACTIONS =
      "select coalesce(json_agg(t), '[]'::json)::text from (select at, action, target_type from"
          + " audit_log where actor_account_id = :account order by at) t";

  private final JdbcClient jdbc;

  public AuditPersonalData(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Map<String, String> sections(AccountId account) {
    return Map.of(
        "auditedActions",
        jdbc.sql(MY_ACTIONS).param("account", account.value()).query(String.class).single());
  }
}
