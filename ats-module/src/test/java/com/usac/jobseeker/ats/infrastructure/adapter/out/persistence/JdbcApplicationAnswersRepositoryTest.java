package com.usac.jobseeker.ats.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.ats.domain.model.AnswerSource;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationAnswer;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.FormQuestion;
import com.usac.jobseeker.ats.domain.model.QuestionType;
import com.usac.jobseeker.ats.infrastructure.AtsPostgres;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Las respuestas del formulario de postulación contra PostgreSQL 17 (ADR-0032). */
class JdbcApplicationAnswersRepositoryTest {

  private static final Instant NOW = Instant.parse("2026-12-08T10:00:00Z");

  private final JdbcClient jdbc = JdbcClient.create(AtsPostgres.dataSource());
  private final JdbcApplicationAnswersRepository store = new JdbcApplicationAnswersRepository(jdbc);
  private final JdbcApplicationRepository applications = new JdbcApplicationRepository(jdbc);
  private final AtsPostgres.Parties parties = AtsPostgres.parties(jdbc);

  private ApplicationId applied() {
    var submission =
        Application.submit(
            new ApplicationId(UUID.randomUUID()),
            parties.profile(),
            new AccountId(parties.account()),
            parties.job(),
            parties.cvFile(),
            UUID.randomUUID(),
            NOW);
    applications.insertIfNoneOpen(submission.application(), submission.change());
    return submission.application().id();
  }

  private static final List<ApplicationAnswer> ANSWERS =
      List.of(
          new ApplicationAnswer(
              new FormQuestion(
                  0,
                  QuestionType.MULTIPLE_CHOICE,
                  "¿Qué modalidad?",
                  true,
                  List.of("REMOTE", "HYBRID", "ONSITE"),
                  "DESIRED_MODALITY",
                  null,
                  List.of()),
              List.of("REMOTE"),
              AnswerSource.AUTO_FILLED_FROM_PROFILE,
              NOW),
          new ApplicationAnswer(
              new FormQuestion(
                  1, QuestionType.TEXT, "Tu portafolio", false, List.of(), null, null, List.of()),
              List.of(),
              AnswerSource.CANDIDATE_PROVIDED,
              NOW));

  @Test
  void theAnswersRoundTripWithTheQuestionAsAsked() {
    ApplicationId application = applied();
    store.insertAll(application, ANSWERS);

    assertThat(store.findByApplication(application)).isEqualTo(ANSWERS);
    assertThat(store.findByApplication(applied())).isEmpty();
  }

  // BR-DATA-05: al anonimizar se vacían las respuestas y se conserva lo demás.
  @Test
  void erasingKeepsTheQuestionTheSourceAndTheDate() {
    ApplicationId application = applied();
    store.insertAll(application, ANSWERS);

    assertThat(store.eraseAnswersOf(new AccountId(parties.account()))).isOne();
    assertThat(store.eraseAnswersOf(new AccountId(parties.account()))).isZero();

    List<ApplicationAnswer> read = store.findByApplication(application);
    assertThat(read).extracting(ApplicationAnswer::value).containsOnly(List.of());
    assertThat(read)
        .extracting(ApplicationAnswer::source)
        .containsExactly(AnswerSource.AUTO_FILLED_FROM_PROFILE, AnswerSource.CANDIDATE_PROVIDED);
    assertThat(read.get(0).question().options()).containsExactly("REMOTE", "HYBRID", "ONSITE");
  }
}
