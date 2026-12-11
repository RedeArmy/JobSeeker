package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.RecruiterProfileStorePort;
import com.usac.jobseeker.cv.domain.model.RecruiterDetails;
import com.usac.jobseeker.cv.domain.model.RecruiterProfile;
import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Adaptador JDBC de `recruiter_profiles` (data-model.md §4.5, ADR-0032). La lista de áreas viaja
 * como JSON; el SQL es constante y el *compare-and-set* sobre la versión es una sola sentencia.
 */
public class JdbcRecruiterProfileRepository implements RecruiterProfileStorePort {

  private static final ObjectMapper JSON = JsonMapper.builder().build();
  private static final String ACCOUNT = "account";
  private static final String COMPANY = "company";
  private static final String AREAS = "areas";
  private static final String VERSION = "version";
  private static final String UPDATED = "updated";

  private final JdbcClient jdbc;

  public JdbcRecruiterProfileRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<RecruiterProfile> findByAccount(AccountId account) {
    return jdbc.sql(
            "select id, company_name, specialization_areas::text as areas, version, updated_at"
                + " from recruiter_profiles where account_id = :account")
        .param(ACCOUNT, account.value())
        .query(
            (rows, n) ->
                new RecruiterProfile(
                    rows.getObject("id", UUID.class),
                    account,
                    new RecruiterDetails(
                        rows.getString("company_name"), fromJson(rows.getString(AREAS))),
                    rows.getLong(VERSION),
                    rows.getObject("updated_at", OffsetDateTime.class).toInstant()))
        .optional();
  }

  @Override
  public boolean insert(RecruiterProfile profile) {
    return jdbc.sql(
                "insert into recruiter_profiles (id, account_id, company_name,"
                    + " specialization_areas, version, created_at, updated_at) values (:id,"
                    + " :account, :company, cast(:areas as jsonb), :version, :updated, :updated)"
                    + " on conflict (account_id) do nothing")
            .param("id", profile.id())
            .param(ACCOUNT, profile.accountId().value())
            .param(COMPANY, profile.details().company())
            .param(AREAS, toJson(profile.details().specializations()))
            .param(VERSION, profile.version())
            .param(UPDATED, Timestamp.from(profile.updatedAt()))
            .update()
        == 1;
  }

  @Override
  public boolean updateIfVersion(RecruiterProfile profile, long expectedVersion) {
    return jdbc.sql(
                "update recruiter_profiles set company_name = :company, specialization_areas ="
                    + " cast(:areas as jsonb), version = :version, updated_at = :updated"
                    + " where account_id = :account and version = :expected")
            .param(COMPANY, profile.details().company())
            .param(AREAS, toJson(profile.details().specializations()))
            .param(VERSION, profile.version())
            .param(UPDATED, Timestamp.from(profile.updatedAt()))
            .param(ACCOUNT, profile.accountId().value())
            .param("expected", expectedVersion)
            .update()
        == 1;
  }

  private static String toJson(List<String> areas) {
    try {
      return JSON.writeValueAsString(areas);
    } catch (JacksonException impossible) {
      throw new IllegalStateException("una lista de textos siempre se serializa", impossible);
    }
  }

  @SuppressWarnings("unchecked")
  private static List<String> fromJson(String raw) {
    try {
      return JSON.readValue(raw, List.class);
    } catch (JacksonException corrupt) {
      throw new IllegalStateException("specialization_areas no es una lista", corrupt);
    }
  }
}
