package com.usac.jobseeker.app.infrastructure.features;

import com.usac.jobseeker.auth.application.usecase.exportmydata.PersonalDataPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Map;
import java.util.Objects;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** En qué pilotos de banderas está la cuenta (REQ-C-05, ADR-0033). */
@Component
class FeatureFlagPersonalData implements PersonalDataPort {

  private static final String MY_PILOTS =
      "select coalesce(json_agg(t), '[]'::json)::text from (select flag_name, added_at from"
          + " feature_flag_accounts where account_id = :account order by flag_name) t";

  private final JdbcClient jdbc;

  FeatureFlagPersonalData(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Map<String, String> sections(AccountId account) {
    return Map.of(
        "featurePilots",
        jdbc.sql(MY_PILOTS).param("account", account.value()).query(String.class).single());
  }
}
