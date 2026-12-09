package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import com.usac.jobseeker.job.domain.model.ApplicationQuestions;
import com.usac.jobseeker.job.domain.model.JobDetails;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.ProfileField;
import com.usac.jobseeker.job.domain.model.QuestionCategory;
import com.usac.jobseeker.job.domain.model.QuestionOrigin;
import com.usac.jobseeker.job.domain.model.QuestionType;
import com.usac.jobseeker.job.domain.model.StandardQuestion;
import com.usac.jobseeker.job.domain.model.StandardQuestionDraft;
import com.usac.jobseeker.job.infrastructure.JobPostgres;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * La bolsa estándar contra la tabla real de su migración (Postgres 17, ADR-0032): la semilla, el
 * *compare-and-set* de los operadores y el origen que guardan las copias.
 */
class JdbcStandardQuestionsTest {

  private static final Instant NOW = Instant.parse("2026-12-08T10:00:00Z");

  private final JdbcClient jdbc = JdbcClient.create(JobPostgres.dataSource());
  private final JdbcStandardQuestionsRepository bank = new JdbcStandardQuestionsRepository(jdbc);

  private StandardQuestion created(boolean active) {
    UUID id = UUID.randomUUID();
    StandardQuestion question =
        new StandardQuestion(
            id,
            "operator-" + id,
            new StandardQuestion.Content(
                QuestionCategory.OTHER,
                QuestionType.SINGLE_CHOICE,
                "¿Turno? " + id,
                List.of("Mañana", "Tarde"),
                null),
            active,
            StandardQuestion.Source.OPERATOR,
            0);
    bank.create(question, NOW);
    return question;
  }

  // BR-APPQ-10: la semilla de la migración ya trae la bolsa inicial, vinculada donde se puede.
  @Test
  void theSeedIsThereWithItsLinksAndValidContent() {
    List<StandardQuestion> seed =
        bank.findActive().stream().filter(q -> q.source() == StandardQuestion.Source.SEED).toList();

    assertThat(seed).hasSize(13);
    assertThat(seed)
        .filteredOn(q -> q.key().equals("language-level"))
        .singleElement()
        .satisfies(
            q -> {
              assertThat(q.content().field()).isEqualTo(ProfileField.LANGUAGE_PROFICIENCY);
              assertThat(q.content().type()).isEqualTo(QuestionType.SINGLE_CHOICE);
            });
    // Cada pregunta de la semilla pasa las mismas reglas que una de operador (BR-APPQ-14).
    assertThat(seed)
        .allSatisfy(
            q -> {
              var c = q.content();
              assertThat(
                      StandardQuestion.Content.of(
                          new StandardQuestionDraft(
                              c.category(), c.type(), c.prompt(), c.options(), c.field())))
                  .isEqualTo(c);
            });
  }

  @Test
  void anUpdateNeedsTheVersionAndRetiredOnesAreStillKnown() {
    StandardQuestion question = created(true);
    var changed =
        new StandardQuestion.Content(
            QuestionCategory.MOTIVATION, QuestionType.TEXT, "¿Por qué?", List.of(), null);

    assertThat(bank.updateIfVersion(question.id(), 0, changed, false, NOW)).isTrue();
    assertThat(bank.updateIfVersion(question.id(), 0, changed, true, NOW)).isFalse();

    StandardQuestion read = bank.find(question.id()).orElseThrow();
    assertThat(read.content()).isEqualTo(changed);
    assertThat(read.active()).isFalse();
    assertThat(read.version()).isEqualTo(1);
    assertThat(bank.findActive()).noneMatch(q -> q.id().equals(question.id()));
    assertThat(bank.findAll()).anyMatch(q -> q.id().equals(question.id()));
    UUID unknown = UUID.randomUUID();
    assertThat(bank.existing(List.of(question.id(), unknown))).isEqualTo(Set.of(question.id()));
    assertThat(bank.existing(List.of())).isEmpty();
  }

  // La base repite la forma: una pregunta de opción sin opciones no entra.
  @Test
  void theDatabaseRejectsAChoiceWithoutOptions() {
    var row =
        jdbc.sql(
                "insert into standard_questions (id, key, category, question_type, prompt,"
                    + " source) values (:id, :key, 'OTHER', 'SINGLE_CHOICE', '¿Turno?', 'OPERATOR')")
            .param("id", UUID.randomUUID())
            .param("key", "bad-" + UUID.randomUUID());

    assertThatThrownBy(row::update).isInstanceOf(DataIntegrityViolationException.class);
  }

  // BR-APPQ-11: la copia recuerda su origen y lo conserva aunque la pregunta se retire.
  @Test
  void aCopyStoresItsOriginWithThePostingQuestions() {
    StandardQuestion question = created(false);
    AccountId owner = new AccountId(UUID.randomUUID());
    jdbc.sql("insert into accounts (id, is_recruiter_enabled) values (:id, true)")
        .param("id", owner.value())
        .update();
    JobPosting draft =
        JobPosting.create(
            new JobPostingId(UUID.randomUUID()),
            owner,
            JobDetails.of("Backend", "Descripción", null, null, null, null, null, null),
            NOW);
    new JdbcJobPostingRepository(jdbc).insert(draft);
    var questions = new JdbcApplicationQuestionsRepository(jdbc);
    List<ApplicationQuestion> copies =
        ApplicationQuestions.of(List.of(question.content().copy(question.id(), true, null)));

    questions.replace(draft.id(), copies);

    assertThat(questions.findByPosting(draft.id()))
        .singleElement()
        .satisfies(
            q -> {
              assertThat(q.origin()).isEqualTo(QuestionOrigin.STANDARD);
              assertThat(q.originId()).isEqualTo(question.id());
            });
    var halfOrigin =
        jdbc.sql("update application_questions set origin_id = null where job_posting_id = :p")
            .param("p", draft.id().value());
    assertThatThrownBy(halfOrigin::update).isInstanceOf(DataIntegrityViolationException.class);
  }
}
