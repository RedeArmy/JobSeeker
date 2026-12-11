package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.cv.application.usecase.hidereportedprofile.ProfileModerationStorePort;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Adaptador JDBC de los perfiles retirados por moderación (TD-087, ADR-0032). Retirar es una sola
 * sentencia: la inserción solo ocurre si el perfil existe y no estaba retirado, y devuelve su
 * cuenta y su versión; de dos órdenes simultáneas solo una escribe.
 */
public class JdbcProfileModerationRepository implements ProfileModerationStorePort {

  private final JdbcClient jdbc;

  public JdbcProfileModerationRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<Hidden> hide(UUID candidateProfileId, Instant now) {
    return jdbc.sql(
            "with hidden as (insert into candidate_profile_moderation (candidate_profile_id,"
                + " hidden_at) select id, :now from candidate_profiles where id = :id"
                + " on conflict do nothing returning candidate_profile_id)"
                + " select p.account_id, p.version from candidate_profiles p"
                + " join hidden h on h.candidate_profile_id = p.id")
        .param("id", candidateProfileId)
        .param("now", Timestamp.from(now))
        .query(
            (rows, n) ->
                new Hidden(rows.getObject("account_id", UUID.class), rows.getLong("version")))
        .optional();
  }

  @Override
  public Optional<Hidden> restore(UUID candidateProfileId) {
    return jdbc.sql(
            "with removed as (delete from candidate_profile_moderation"
                + " where candidate_profile_id = :id returning candidate_profile_id)"
                + " select p.account_id, p.version from candidate_profiles p"
                + " join removed r on r.candidate_profile_id = p.id")
        .param("id", candidateProfileId)
        .query(
            (rows, n) ->
                new Hidden(rows.getObject("account_id", UUID.class), rows.getLong("version")))
        .optional();
  }

  @Override
  public Set<UUID> hiddenAmong(Collection<UUID> candidateProfileIds) {
    Set<UUID> hidden = new HashSet<>();
    if (candidateProfileIds.isEmpty()) {
      return hidden;
    }
    jdbc.sql(
            "select candidate_profile_id from candidate_profile_moderation"
                + " where candidate_profile_id = any(:ids)")
        .param("ids", candidateProfileIds.toArray(UUID[]::new))
        .query((rows, n) -> hidden.add(rows.getObject("candidate_profile_id", UUID.class)))
        .list();
    return hidden;
  }
}
