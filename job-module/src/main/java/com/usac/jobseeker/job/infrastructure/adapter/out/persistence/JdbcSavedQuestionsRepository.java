package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.SavedQuestionsStorePort;
import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import com.usac.jobseeker.job.domain.model.MappingSource;
import com.usac.jobseeker.job.domain.model.ProfileField;
import com.usac.jobseeker.job.domain.model.QuestionType;
import com.usac.jobseeker.job.domain.model.SavedQuestion;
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
 * Adaptador JDBC de `saved_questions` (ADR-0032). Una bolsa es la de una empresa o la personal de
 * una cuenta; las consultas la expresan con `(:company is null …)` en vez de concatenar SQL.
 */
public class JdbcSavedQuestionsRepository implements SavedQuestionsStorePort {

  private static final String PROMPT = "prompt";
  private static final String REQUIRED = "required";
  private static final String OPTIONS_COLUMN = "options";

  private static final String COLUMNS =
      "select id, company_id, owner_account_id, question_type, prompt, required,"
          + " options::text as options, profile_field, field_parameter, mapping_source, version"
          + " from saved_questions";
  // La bolsa de la empresa o, sin empresa, la personal de la cuenta.
  private static final String IN_BANK =
      " ((cast(:company as uuid) is not null and company_id = :company)"
          + " or (cast(:company as uuid) is null and company_id is null"
          + " and owner_account_id = :owner))";
  private static final String COMPANY = "company";
  private static final String OWNER = "owner";
  private static final ObjectMapper MAPPER = JsonMapper.builder().build();
  private static final TypeReference<List<String>> STRINGS = new TypeReference<>() {};

  private final JdbcClient jdbc;

  public JdbcSavedQuestionsRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<SavedQuestion> findBank(Bank bank) {
    return jdbc.sql(COLUMNS + " where" + IN_BANK + " order by created_at, id")
        .param(COMPANY, bank.companyId())
        .param(OWNER, bank.owner().value())
        .query((rows, n) -> map(rows))
        .list();
  }

  @Override
  public Optional<SavedQuestion> find(UUID id) {
    return jdbc.sql(COLUMNS + " where id = :id")
        .param("id", id)
        .query((rows, n) -> map(rows))
        .optional();
  }

  @Override
  public Set<UUID> inBank(Bank bank, Collection<UUID> ids) {
    if (ids.isEmpty()) {
      return Set.of();
    }
    return new HashSet<>(
        jdbc.sql(
                "select id from saved_questions where id = any(cast(:ids as uuid[])) and" + IN_BANK)
            .param("ids", ids.toArray(UUID[]::new))
            .param(COMPANY, bank.companyId())
            .param(OWNER, bank.owner().value())
            .query(UUID.class)
            .list());
  }

  @Override
  public boolean createWithin(Bank bank, SavedQuestion question, int limit, Instant now) {
    ApplicationQuestion q = question.question();
    // Una sola sentencia: inserta solo si la bolsa no está llena.
    return jdbc.sql(
                "insert into saved_questions (id, company_id, owner_account_id, question_type,"
                    + " prompt, required, options, profile_field, field_parameter,"
                    + " mapping_source, version, created_at, updated_at)"
                    + " select :id, :company, :owner, :type, :prompt, :required,"
                    + " cast(:options as jsonb), :field, :parameter, :source, 0, :now, :now"
                    + " where (select count(*) from saved_questions where"
                    + IN_BANK
                    + ") < :limit")
            .param("id", question.id())
            .param(COMPANY, bank.companyId())
            .param(OWNER, bank.owner().value())
            .param("type", q.type().name())
            .param(PROMPT, q.prompt())
            .param(REQUIRED, q.required())
            .param(OPTIONS_COLUMN, options(q))
            .param("field", q.field() == null ? null : q.field().name())
            .param("parameter", q.fieldParameter())
            .param("source", q.mappingSource() == null ? null : q.mappingSource().name())
            .param("now", Timestamp.from(now))
            .param("limit", limit)
            .update()
        == 1;
  }

  @Override
  public boolean updateIfVersion(
      UUID id, long expectedVersion, ApplicationQuestion question, Instant now) {
    return jdbc.sql(
                "update saved_questions set question_type = :type, prompt = :prompt,"
                    + " required = :required, options = cast(:options as jsonb),"
                    + " profile_field = :field, field_parameter = :parameter,"
                    + " mapping_source = :source, version = version + 1, updated_at = :now"
                    + " where id = :id and version = :expected")
            .param("id", id)
            .param("expected", expectedVersion)
            .param("type", question.type().name())
            .param(PROMPT, question.prompt())
            .param(REQUIRED, question.required())
            .param(OPTIONS_COLUMN, options(question))
            .param("field", question.field() == null ? null : question.field().name())
            .param("parameter", question.fieldParameter())
            .param(
                "source", question.mappingSource() == null ? null : question.mappingSource().name())
            .param("now", Timestamp.from(now))
            .update()
        == 1;
  }

  @Override
  public boolean deleteIfVersion(UUID id, long expectedVersion) {
    return jdbc.sql("delete from saved_questions where id = :id and version = :expected")
            .param("id", id)
            .param("expected", expectedVersion)
            .update()
        == 1;
  }

  @Override
  public int moveToCompany(AccountId owner, UUID companyId) {
    return jdbc.sql(
            "update saved_questions set company_id = :company, version = version + 1"
                + " where owner_account_id = :owner and company_id is null")
        .param(COMPANY, companyId)
        .param(OWNER, owner.value())
        .update();
  }

  @Override
  public int deletePersonal(AccountId owner) {
    return jdbc.sql(
            "delete from saved_questions where owner_account_id = :owner and company_id is null")
        .param(OWNER, owner.value())
        .update();
  }

  private static String options(ApplicationQuestion q) {
    return q.options().isEmpty() ? null : MAPPER.writeValueAsString(q.options());
  }

  private static SavedQuestion map(ResultSet rows) throws SQLException {
    String field = rows.getString("profile_field");
    String source = rows.getString("mapping_source");
    String options = rows.getString(OPTIONS_COLUMN);
    return new SavedQuestion(
        rows.getObject("id", UUID.class),
        Optional.ofNullable(rows.getObject("company_id", UUID.class)),
        new AccountId(rows.getObject("owner_account_id", UUID.class)),
        new ApplicationQuestion(
            QuestionType.valueOf(rows.getString("question_type")),
            rows.getString(PROMPT),
            rows.getBoolean(REQUIRED),
            options == null ? List.of() : MAPPER.readValue(options, STRINGS),
            field == null ? null : ProfileField.valueOf(field),
            rows.getString("field_parameter"),
            source == null ? null : MappingSource.valueOf(source)),
        rows.getLong("version"));
  }
}
