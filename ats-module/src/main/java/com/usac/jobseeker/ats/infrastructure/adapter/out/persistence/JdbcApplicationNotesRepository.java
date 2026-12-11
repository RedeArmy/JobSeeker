package com.usac.jobseeker.ats.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.ats.application.support.ApplicationNotesStorePort;
import com.usac.jobseeker.ats.domain.model.ApplicationNote;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Adaptador JDBC de las notas internas (REQ-R-02, ADR-0032). Editar y quitar condicionan por autor
 * en la misma sentencia: una nota ajena no se toca aunque se conozca su identificador.
 */
public class JdbcApplicationNotesRepository implements ApplicationNotesStorePort {

  private static final String ID = "id";
  private static final String AUTHOR = "author";

  private final JdbcClient jdbc;

  public JdbcApplicationNotesRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<ApplicationNote> findByApplication(UUID applicationId) {
    return jdbc.sql(
            "select id, application_id, author_account_id, body, created_at, updated_at,"
                + " erased_at is not null as erased from application_notes"
                + " where application_id = :application order by created_at, id")
        .param("application", applicationId)
        .query(
            (rows, n) ->
                new ApplicationNote(
                    rows.getObject(ID, UUID.class),
                    rows.getObject("application_id", UUID.class),
                    new AccountId(rows.getObject("author_account_id", UUID.class)),
                    rows.getString("body"),
                    rows.getTimestamp("created_at").toInstant(),
                    rows.getTimestamp("updated_at").toInstant(),
                    rows.getBoolean("erased")))
        .list();
  }

  @Override
  public void insert(ApplicationNote note) {
    jdbc.sql(
            "insert into application_notes (id, application_id, author_account_id, body,"
                + " created_at, updated_at) values (:id, :application, :author, :body, :created,"
                + " :updated)")
        .param(ID, note.id())
        .param("application", note.applicationId())
        .param(AUTHOR, note.author().value())
        .param("body", note.body())
        .param("created", Timestamp.from(note.createdAt()))
        .param("updated", Timestamp.from(note.updatedAt()))
        .update();
  }

  @Override
  public boolean update(UUID noteId, AccountId author, String body, Instant now) {
    return jdbc.sql(
                "update application_notes set body = :body, updated_at = :now where id = :id"
                    + " and author_account_id = :author and erased_at is null")
            .param(ID, noteId)
            .param(AUTHOR, author.value())
            .param("body", body)
            .param("now", Timestamp.from(now))
            .update()
        == 1;
  }

  @Override
  public boolean delete(UUID noteId, AccountId author) {
    return jdbc.sql("delete from application_notes where id = :id and author_account_id = :author")
            .param(ID, noteId)
            .param(AUTHOR, author.value())
            .update()
        == 1;
  }

  @Override
  public int eraseNotesOf(AccountId candidate, Instant now) {
    return jdbc.sql(
            "update application_notes set body = '', erased_at = :now where erased_at is null"
                + " and application_id in (select id from applications"
                + " where candidate_account_id = :candidate)")
        .param("now", Timestamp.from(now))
        .param("candidate", candidate.value())
        .update();
  }
}
