package com.usac.jobseeker.ats.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.ats.application.support.ApplicationAnswersStorePort;
import com.usac.jobseeker.ats.domain.model.AnswerSource;
import com.usac.jobseeker.ats.domain.model.ApplicationAnswer;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.FormQuestion;
import com.usac.jobseeker.ats.domain.model.QuestionType;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Adaptador JDBC de `application_answers` (ADR-0032). Como los follow-ups, las listas viajan como
 * `text[]` y PostgreSQL las convierte a `jsonb`.
 */
public class JdbcApplicationAnswersRepository implements ApplicationAnswersStorePort {

  private static final String APPLICATION = "application";

  private final JdbcClient jdbc;

  public JdbcApplicationAnswersRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void insertAll(ApplicationId application, List<ApplicationAnswer> answers) {
    for (ApplicationAnswer answer : answers) {
      FormQuestion q = answer.question();
      jdbc.sql(
              "insert into application_answers (id, application_id, position, question_type,"
                  + " question_prompt, question_required, question_options, profile_field,"
                  + " field_parameter, answer_value, source, confirmed_by_candidate, answered_at)"
                  + " values (:id, :application, :position, :type, :prompt, :required,"
                  + " case when :hasOptions then to_jsonb(cast(:options as text[])) end, :field,"
                  + " :parameter, case when :hasValue then to_jsonb(cast(:value as text[])) end,"
                  + " :source, true, :at)")
          .param("id", UUID.randomUUID())
          .param(APPLICATION, application.value())
          .param("position", q.position())
          .param("type", q.type().name())
          .param("prompt", q.prompt())
          .param("required", q.required())
          .param("hasOptions", !q.options().isEmpty())
          .param("options", q.options().toArray(String[]::new))
          .param("field", q.field())
          .param("parameter", q.fieldParameter())
          .param("hasValue", !answer.value().isEmpty())
          .param("value", answer.value().toArray(String[]::new))
          .param("source", answer.source().name())
          .param("at", OffsetDateTime.ofInstant(answer.answeredAt(), ZoneOffset.UTC))
          .update();
    }
  }

  @Override
  public List<ApplicationAnswer> findByApplication(ApplicationId application) {
    return jdbc.sql(
            "select position, question_type, question_prompt, question_required,"
                + " array(select jsonb_array_elements_text(coalesce(question_options,"
                + " '[]'::jsonb))) as options, profile_field, field_parameter,"
                + " array(select jsonb_array_elements_text(coalesce(answer_value, '[]'::jsonb)))"
                + " as answer, source, answered_at"
                + " from application_answers where application_id = :application order by position")
        .param(APPLICATION, application.value())
        .query(JdbcApplicationAnswersRepository::answer)
        .list();
  }

  @Override
  public int eraseAnswersOf(AccountId candidate) {
    return jdbc.sql(
            "update application_answers w set answer_value = null from applications a"
                + " where w.application_id = a.id and a.candidate_account_id = :candidate"
                + " and w.answer_value is not null and w.question_type <> 'FILE_UPLOAD'")
        .param("candidate", candidate.value())
        .update();
  }

  // Lo que se lee ya no lleva el prellenado: el origen guardado es lo que cuenta.
  private static ApplicationAnswer answer(ResultSet rows, int n) throws SQLException {
    return new ApplicationAnswer(
        new FormQuestion(
            rows.getInt("position"),
            QuestionType.valueOf(rows.getString("question_type")),
            rows.getString("question_prompt"),
            rows.getBoolean("question_required"),
            strings(rows.getArray("options")),
            rows.getString("profile_field"),
            rows.getString("field_parameter"),
            List.of()),
        strings(rows.getArray("answer")),
        AnswerSource.valueOf(rows.getString("source")),
        rows.getObject("answered_at", OffsetDateTime.class).toInstant());
  }

  private static List<String> strings(Array array) throws SQLException {
    return array == null ? List.of() : List.of((String[]) array.getArray());
  }
}
