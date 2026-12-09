package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.job.application.support.StandardQuestionsStorePort;
import com.usac.jobseeker.job.domain.model.ProfileField;
import com.usac.jobseeker.job.domain.model.QuestionCategory;
import com.usac.jobseeker.job.domain.model.QuestionType;
import com.usac.jobseeker.job.domain.model.StandardQuestion;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Adaptador JDBC de `standard_questions` (ADR-0032). Las opciones viajan como texto JSON, igual que
 * en `application_questions`, para que una copia sea el mismo arreglo.
 */
public class JdbcStandardQuestionsRepository implements StandardQuestionsStorePort {

  private static final String CATEGORY = "category";
  private static final String PROMPT = "prompt";
  private static final String OPTIONS_COLUMN = "options";
  private static final String ACTIVE = "active";

  private static final String COLUMNS =
      "select id, key, category, question_type, prompt, options::text as options, profile_field,"
          + " active, source, version from standard_questions";
  // El orden de la pantalla: por categoría y, dentro de ella, por texto.
  private static final String ORDER = " order by category, prompt, id";
  private static final ObjectMapper MAPPER = JsonMapper.builder().build();
  private static final TypeReference<List<String>> STRINGS = new TypeReference<>() {};

  private final JdbcClient jdbc;

  public JdbcStandardQuestionsRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<StandardQuestion> findActive() {
    return jdbc.sql(COLUMNS + " where active" + ORDER).query((rows, n) -> map(rows)).list();
  }

  @Override
  public List<StandardQuestion> findAll() {
    return jdbc.sql(COLUMNS + ORDER).query((rows, n) -> map(rows)).list();
  }

  @Override
  public Optional<StandardQuestion> find(UUID id) {
    return jdbc.sql(COLUMNS + " where id = :id")
        .param("id", id)
        .query((rows, n) -> map(rows))
        .optional();
  }

  @Override
  public Set<UUID> existing(Collection<UUID> ids) {
    if (ids.isEmpty()) {
      return Set.of();
    }
    return new HashSet<>(
        jdbc.sql("select id from standard_questions where id = any(cast(:ids as uuid[]))")
            .param("ids", ids.toArray(UUID[]::new))
            .query(UUID.class)
            .list());
  }

  @Override
  public void create(StandardQuestion question, Instant now) {
    StandardQuestion.Content c = question.content();
    jdbc.sql(
            "insert into standard_questions (id, key, category, question_type, prompt, options,"
                + " profile_field, active, source, version, created_at, updated_at) values (:id,"
                + " :key, :category, :type, :prompt, cast(:options as jsonb), :field, :active,"
                + " :source, :version, :now, :now)")
        .param("id", question.id())
        .param("key", question.key())
        .param(CATEGORY, c.category().name())
        .param("type", c.type().name())
        .param(PROMPT, c.prompt())
        .param(OPTIONS_COLUMN, options(c))
        .param("field", c.field() == null ? null : c.field().name())
        .param(ACTIVE, question.active())
        .param("source", question.source().name())
        .param("version", question.version())
        .param("now", Timestamp.from(now))
        .update();
  }

  @Override
  public boolean updateIfVersion(
      UUID id,
      long expectedVersion,
      StandardQuestion.Content content,
      boolean active,
      Instant now) {
    return jdbc.sql(
                "update standard_questions set category = :category, question_type = :type,"
                    + " prompt = :prompt, options = cast(:options as jsonb), profile_field = :field,"
                    + " active = :active, version = version + 1, updated_at = :now"
                    + " where id = :id and version = :expected")
            .param("id", id)
            .param("expected", expectedVersion)
            .param(CATEGORY, content.category().name())
            .param("type", content.type().name())
            .param(PROMPT, content.prompt())
            .param(OPTIONS_COLUMN, options(content))
            .param("field", content.field() == null ? null : content.field().name())
            .param(ACTIVE, active)
            .param("now", Timestamp.from(now))
            .update()
        == 1;
  }

  private static String options(StandardQuestion.Content c) {
    return c.options().isEmpty() ? null : MAPPER.writeValueAsString(c.options());
  }

  private static StandardQuestion map(ResultSet rows) throws SQLException {
    String field = rows.getString("profile_field");
    String options = rows.getString(OPTIONS_COLUMN);
    return new StandardQuestion(
        rows.getObject("id", UUID.class),
        rows.getString("key"),
        new StandardQuestion.Content(
            QuestionCategory.valueOf(rows.getString(CATEGORY)),
            QuestionType.valueOf(rows.getString("question_type")),
            rows.getString(PROMPT),
            options == null ? List.of() : MAPPER.readValue(options, STRINGS),
            field == null ? null : ProfileField.valueOf(field)),
        rows.getBoolean(ACTIVE),
        StandardQuestion.Source.valueOf(rows.getString("source")),
        rows.getLong("version"));
  }
}
