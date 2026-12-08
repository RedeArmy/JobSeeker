package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.job.application.support.ApplicationQuestionsStorePort;
import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.MappingSource;
import com.usac.jobseeker.job.domain.model.ProfileField;
import com.usac.jobseeker.job.domain.model.QuestionOrigin;
import com.usac.jobseeker.job.domain.model.QuestionType;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Las preguntas de postulación en `application_questions` (ADR-0032: SQL constante y parámetros con
 * nombre). El conjunto se reemplaza entero en dos sentencias, como las reglas de elegibilidad; las
 * opciones viajan como texto JSON por fila, porque `unnest` no admite arreglos de arreglos.
 */
public class JdbcApplicationQuestionsRepository implements ApplicationQuestionsStorePort {

  private static final String POSTING = "posting";
  private static final ObjectMapper MAPPER = JsonMapper.builder().build();
  private static final TypeReference<List<String>> STRINGS = new TypeReference<>() {};

  private final JdbcClient jdbc;

  public JdbcApplicationQuestionsRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<ApplicationQuestion> findByPosting(JobPostingId id) {
    return jdbc.sql(
            "select question_type, prompt, required, options::text as options, profile_field,"
                + " field_parameter, mapping_source, origin_kind, origin_id from application_questions"
                + " where job_posting_id = :posting order by position")
        .param(POSTING, id.value())
        .query(
            (rows, n) -> {
              String field = rows.getString("profile_field");
              String source = rows.getString("mapping_source");
              String options = rows.getString("options");
              String origin = rows.getString("origin_kind");
              return new ApplicationQuestion(
                  QuestionType.valueOf(rows.getString("question_type")),
                  rows.getString("prompt"),
                  rows.getBoolean("required"),
                  options == null ? List.of() : MAPPER.readValue(options, STRINGS),
                  field == null ? null : ProfileField.valueOf(field),
                  rows.getString("field_parameter"),
                  source == null ? null : MappingSource.valueOf(source),
                  origin == null ? null : QuestionOrigin.valueOf(origin),
                  rows.getObject("origin_id", UUID.class));
            })
        .list();
  }

  @Override
  public void replace(JobPostingId id, List<ApplicationQuestion> questions) {
    jdbc.sql("delete from application_questions where job_posting_id = :posting")
        .param(POSTING, id.value())
        .update();
    if (questions.isEmpty()) {
      return;
    }
    // La posición sale del orden de los arreglos (`with ordinality`, que empieza en 1).
    jdbc.sql(
            "insert into application_questions (id, job_posting_id, position, question_type,"
                + " prompt, required, options, profile_field, field_parameter, mapping_source,"
                + " origin_kind, origin_id)"
                + " select id, :posting, ord - 1, t, p, r, cast(o as jsonb), f, fp, s, ok, oi"
                + " from unnest(cast(:ids as uuid[]), cast(:types as text[]),"
                + " cast(:prompts as text[]), cast(:required as boolean[]),"
                + " cast(:options as text[]), cast(:fields as text[]),"
                + " cast(:parameters as text[]), cast(:sources as text[]),"
                + " cast(:origins as text[]), cast(:originIds as uuid[]))"
                + " with ordinality as x(id, t, p, r, o, f, fp, s, ok, oi, ord)")
        .param(POSTING, id.value())
        .param("ids", questions.stream().map(q -> UUID.randomUUID()).toArray(UUID[]::new))
        .param("types", questions.stream().map(q -> q.type().name()).toArray(String[]::new))
        .param(
            "prompts", questions.stream().map(ApplicationQuestion::prompt).toArray(String[]::new))
        .param(
            "required",
            questions.stream().map(ApplicationQuestion::required).toArray(Boolean[]::new))
        .param(
            "options",
            questions.stream()
                .map(q -> q.options().isEmpty() ? null : MAPPER.writeValueAsString(q.options()))
                .toArray(String[]::new))
        .param(
            "fields",
            questions.stream()
                .map(q -> q.field() == null ? null : q.field().name())
                .toArray(String[]::new))
        .param(
            "parameters",
            questions.stream().map(ApplicationQuestion::fieldParameter).toArray(String[]::new))
        .param(
            "sources",
            questions.stream()
                .map(q -> q.mappingSource() == null ? null : q.mappingSource().name())
                .toArray(String[]::new))
        .param(
            "origins",
            questions.stream()
                .map(q -> q.origin() == null ? null : q.origin().name())
                .toArray(String[]::new))
        .param(
            "originIds", questions.stream().map(ApplicationQuestion::originId).toArray(UUID[]::new))
        .update();
  }
}
