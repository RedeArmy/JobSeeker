package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.ApplicationQuestionsView;
import com.usac.jobseeker.job.application.usecase.getapplicationquestions.GetApplicationQuestionsQuery;
import com.usac.jobseeker.job.application.usecase.manageapplicationquestions.ManageApplicationQuestionsCommand;
import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import com.usac.jobseeker.job.domain.model.ApplicationQuestionDraft;
import com.usac.jobseeker.job.domain.model.ApplicationQuestions;
import com.usac.jobseeker.job.domain.model.JobDetails;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.MappingSource;
import com.usac.jobseeker.job.domain.model.ProfileField;
import com.usac.jobseeker.job.domain.model.QuestionType;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Las preguntas de postulación en la API (TDD de job §10.9, sub-paso 1). */
class ApplicationQuestionsWebTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final JobPostingId postingId = new JobPostingId(UUID.randomUUID());
  private final List<Object> received = new ArrayList<>();
  private final JobPosting posting =
      JobPosting.create(
          postingId,
          new AccountId(caller),
          JobDetails.of("Backend", "Servicios", null, null, null, null, null, null),
          Instant.parse("2026-12-08T10:00:00Z"));
  private final List<ApplicationQuestion> questions =
      ApplicationQuestions.of(
          List.of(
              new ApplicationQuestionDraft(
                  QuestionType.SINGLE_CHOICE,
                  "¿Cuándo empiezas?",
                  true,
                  List.of("Ya", "En un mes"),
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
                  MappingSource.AI_SUGGESTED_ACCEPTED)));

  @Test
  void theQuestionsGoBothWaysWithoutLosingAnything() {
    var controller =
        new ApplicationQuestionsController(
            query -> {
              received.add(query);
              return new ApplicationQuestionsView(posting, questions, false);
            },
            command -> {
              received.add(command);
              return new ApplicationQuestionsView(posting, questions, true);
            });
    String id = postingId.value().toString();

    var shown = controller.questions(principal, id);
    assertThat(shown.jobPostingId()).isEqualTo(id);
    assertThat(shown.version()).isEqualTo(posting.version());
    assertThat(shown.configurable()).isFalse();
    assertThat(shown.questions().get(0).options()).containsExactly("Ya", "En un mes");
    assertThat(shown.questions().get(1).options()).isNull();
    assertThat(shown.questions().get(1).type()).isEqualTo(QuestionType.SINGLE_CHOICE);

    var body =
        new ApplicationQuestionsContract.Replace(
            new ArrayList<>(Arrays.asList(shown.questions().get(1), null)), 4L);
    assertThat(controller.replace(principal, id, body).configurable()).isTrue();

    assertThat(received.get(0))
        .isEqualTo(new GetApplicationQuestionsQuery(new AccountId(caller), postingId));
    var command = (ManageApplicationQuestionsCommand) received.get(1);
    assertThat(command.expectedVersion()).isEqualTo(4L);
    // Lo que se lee se puede volver a enviar tal cual y vuelve a dar la misma pregunta.
    assertThat(ApplicationQuestions.of(command.questions().subList(0, 1)))
        .containsExactly(questions.get(1));
    assertThat(command.questions().get(1)).isNull();
    assertThat(new ApplicationQuestionsContract.Replace(null, 1L).drafts()).isEmpty();

    var noVersion = new ApplicationQuestionsContract.Replace(List.of(), null);
    assertThatThrownBy(() -> controller.replace(principal, id, noVersion))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> controller.questions(principal, "no-es-uuid"))
        .isInstanceOf(NotFoundException.class);
  }
}
