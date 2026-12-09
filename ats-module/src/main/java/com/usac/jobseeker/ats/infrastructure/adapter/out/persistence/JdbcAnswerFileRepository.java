package com.usac.jobseeker.ats.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.ats.application.support.AnswerFileStorePort;
import com.usac.jobseeker.ats.domain.model.AnswerFile;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.rules.FileType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Los archivos de respuesta (data-model.md §4.18) con SQL constante y valores solo como parámetros
 * (ADR-0032). Cada cambio de estado es una sola sentencia condicional: así dos respuestas que usan
 * el mismo archivo a la vez no pueden ganar las dos.
 */
public class JdbcAnswerFileRepository implements AnswerFileStorePort {

  private static final String COLUMNS =
      "id, owner_account_id, object_key, display_name, file_type, size_bytes, sha256, uploaded_at,"
          + " application_id, erased_at";
  private static final String OWNER = "owner";
  private static final String IDS = "ids";

  private final JdbcClient jdbc;

  public JdbcAnswerFileRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void insert(AnswerFile file) {
    jdbc.sql(
            "insert into answer_files (id, owner_account_id, object_key, display_name, file_type,"
                + " size_bytes, sha256, uploaded_at) values (:id, :owner, :key, :name, :type,"
                + " :size, :sha, :at)")
        .param("id", file.id())
        .param(OWNER, file.owner().value())
        .param("key", file.objectKey())
        .param("name", file.displayName())
        .param("type", file.type().name())
        .param("size", file.sizeBytes())
        .param("sha", file.sha256())
        .param("at", OffsetDateTime.ofInstant(file.uploadedAt(), ZoneOffset.UTC))
        .update();
  }

  @Override
  public long countUnattached(AccountId owner) {
    return jdbc.sql(
            "select count(*) from answer_files where owner_account_id = :owner"
                + " and application_id is null and erased_at is null")
        .param(OWNER, owner.value())
        .query(Long.class)
        .single();
  }

  @Override
  public Optional<AnswerFile> findById(UUID id) {
    return jdbc.sql("select " + COLUMNS + " from answer_files where id = :id")
        .param("id", id)
        .query(JdbcAnswerFileRepository::file)
        .optional();
  }

  @Override
  public List<AnswerFile> findAll(Collection<UUID> ids) {
    return jdbc.sql("select " + COLUMNS + " from answer_files where id = any(:ids)")
        .param(IDS, ids.toArray(UUID[]::new))
        .query(JdbcAnswerFileRepository::file)
        .list();
  }

  @Override
  public Set<UUID> usable(AccountId owner, Collection<UUID> ids) {
    return new HashSet<>(
        jdbc.sql(
                "select id from answer_files where id = any(:ids) and owner_account_id = :owner"
                    + " and application_id is null and erased_at is null")
            .param(IDS, ids.toArray(UUID[]::new))
            .param(OWNER, owner.value())
            .query(UUID.class)
            .list());
  }

  @Override
  public int attach(AccountId owner, Collection<UUID> ids, ApplicationId application, Instant at) {
    return jdbc.sql(
            "update answer_files set application_id = :application, attached_at = :at"
                + " where id = any(:ids) and owner_account_id = :owner"
                + " and application_id is null and erased_at is null")
        .param("application", application.value())
        .param("at", OffsetDateTime.ofInstant(at, ZoneOffset.UTC))
        .param(IDS, ids.toArray(UUID[]::new))
        .param(OWNER, owner.value())
        .update();
  }

  // El nombre se reemplaza porque puede llevar el de la persona (BR-DATA-05); la clave sigue ahí
  // hasta que el consumidor confirme el borrado, pero ya nadie la presenta.
  @Override
  public List<String> eraseOf(AccountId owner) {
    return jdbc.sql(
            "update answer_files set erased_at = now(), display_name = 'archivo'"
                + " where owner_account_id = :owner and erased_at is null returning object_key")
        .param(OWNER, owner.value())
        .query(String.class)
        .list();
  }

  // `skip locked`: dos instancias que reconcilien a la vez no se pisan.
  @Override
  public List<String> discardUnattachedBefore(Instant cutoff, int limit) {
    return jdbc.sql(
            "delete from answer_files where id in (select id from answer_files"
                + " where application_id is null and uploaded_at < :cutoff"
                + " order by uploaded_at limit :limit for update skip locked) returning object_key")
        .param("cutoff", OffsetDateTime.ofInstant(cutoff, ZoneOffset.UTC))
        .param("limit", limit)
        .query(String.class)
        .list();
  }

  @Override
  public Set<String> referenced(Collection<String> keys) {
    return new HashSet<>(
        jdbc.sql("select object_key from answer_files where object_key = any(:keys)")
            .param("keys", keys.toArray(String[]::new))
            .query(String.class)
            .list());
  }

  private static AnswerFile file(ResultSet rows, int n) throws SQLException {
    UUID application = rows.getObject("application_id", UUID.class);
    return new AnswerFile(
        rows.getObject("id", UUID.class),
        new AccountId(rows.getObject("owner_account_id", UUID.class)),
        rows.getString("object_key"),
        rows.getString("display_name"),
        FileType.valueOf(rows.getString("file_type")),
        rows.getLong("size_bytes"),
        rows.getString("sha256"),
        rows.getObject("uploaded_at", OffsetDateTime.class).toInstant(),
        application == null ? null : new ApplicationId(application),
        rows.getObject("erased_at", OffsetDateTime.class) != null);
  }
}
