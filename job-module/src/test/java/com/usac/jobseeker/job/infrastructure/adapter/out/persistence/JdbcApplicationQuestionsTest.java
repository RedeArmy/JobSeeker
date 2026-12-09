package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import com.usac.jobseeker.job.domain.model.ApplicationQuestionDraft;
import com.usac.jobseeker.job.domain.model.ApplicationQuestions;
import com.usac.jobseeker.job.domain.model.JobDetails;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.MappingSource;
import com.usac.jobseeker.job.domain.model.ProfileField;
import com.usac.jobseeker.job.domain.model.QuestionType;
import com.usac.jobseeker.job.infrastructure.JobPostgres;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Las preguntas de postulación contra la tabla real de su migración (Postgres 17, ADR-0032): el
 * reemplazo del conjunto en orden y los `CHECK` que la base repite como última defensa.
 */
class JdbcApplicationQuestionsTest {

  private final JdbcClient jdbc = JdbcClient.create(JobPostgres.dataSource());
  private final JdbcApplicationQuestionsRepository questions =
      new JdbcApplicationQuestionsRepository(jdbc);
  private JobPostingId posting;
  private AccountId owner;

  @BeforeEach
  void newPosting() {
    owner = new AccountId(UUID.randomUUID());
    jdbc.sql("insert into accounts (id, is_recruiter_enabled) values (:id, true)")
        .param("id", owner.value())
        .update();
    JobPosting draft =
        JobPosting.create(
            new JobPostingId(UUID.randomUUID()),
            owner,
            JobDetails.of("Backend", "Descripción", null, null, null, null, null, null),
            Instant.parse("2026-12-08T10:00:00Z"));
    new JdbcJobPostingRepository(jdbc).insert(draft);
    posting = draft.id();
  }

  private static List<ApplicationQuestion> sample() {
    return ApplicationQuestions.of(
        List.of(
            new ApplicationQuestionDraft(
                QuestionType.MULTIPLE_CHOICE,
                "¿Qué turnos?",
                true,
                List.of("Mañana", "Tarde", "Noche"),
                null,
                null,
                null),
            new ApplicationQuestionDraft(
                null,
                "¿Qué nivel de inglés?",
                false,
                null,
                ProfileField.LANGUAGE_PROFICIENCY,
                "en",
                MappingSource.AI_SUGGESTED_ACCEPTED),
            new ApplicationQuestionDraft(
                QuestionType.TEXT, "¿Por qué\nte interesa?", false, null, null, null, null),
            new ApplicationQuestionDraft(
                QuestionType.FILE_UPLOAD, "Adjunta tu carta", true, null, null, null, null)));
  }

  @Test
  void theSetIsReadBackIdenticalAndInOrder() {
    questions.replace(posting, sample());

    assertThat(questions.findByPosting(posting)).isEqualTo(sample());
  }

  @Test
  void replacingKeepsOnlyTheNewSetAndAnEmptySetClearsIt() {
    questions.replace(posting, sample());
    List<ApplicationQuestion> one = sample().subList(2, 3);

    questions.replace(posting, one);
    assertThat(questions.findByPosting(posting)).isEqualTo(one);

    questions.replace(posting, List.of());
    assertThat(questions.findByPosting(posting)).isEmpty();
  }

  // Son contenido del reclutador: salen con su vacante en la exportación de sus datos.
  @Test
  void theOwnersDataExportCarriesTheQuestionsWithTheirPosting() {
    questions.replace(posting, sample());

    String postings = new JdbcJobPersonalData(jdbc).sections(owner).get("jobPostings");

    assertThat(postings)
        .contains("\"application_questions\"")
        .contains("¿Qué turnos?")
        .contains("\"LANGUAGE_PROFICIENCY\"")
        .contains("\"Mañana\", \"Tarde\", \"Noche\"");
  }

  // La base repite lo esencial: una de opción sin opciones o una vinculada sin origen no entran.
  private void insertRow(String insert, int position, String type, String options, String field) {
    jdbc.sql(insert)
        .param("posting", posting.value())
        .param("position", position)
        .param("type", type)
        .param("options", options)
        .param("field", field)
        .param("source", null)
        .update();
  }

  @Test
  void theDatabaseRejectsAMalformedQuestion() {
    String insert =
        "insert into application_questions (id, job_posting_id, position, question_type, prompt,"
            + " options, profile_field, mapping_source)"
            + " values (gen_random_uuid(), :posting, :position, :type, 'p', cast(:options as jsonb),"
            + " :field, :source)";

    assertThatThrownBy(() -> insertRow(insert, 0, "SINGLE_CHOICE", null, null))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() -> insertRow(insert, 1, "NUMBER", null, "YEARS_OF_EXPERIENCE"))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() -> insertRow(insert, 2, "FILE_UPLOAD", "[\"a\", \"b\"]", null))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() -> insertRow(insert, 3, "VIDEO", null, null))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
