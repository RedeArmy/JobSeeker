package com.usac.jobseeker.ats.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.ats.application.usecase.eraseapplicationanswers.EraseApplicationAnswersService;
import com.usac.jobseeker.ats.domain.model.AnswerSource;
import com.usac.jobseeker.ats.domain.model.ApplicationAnswer;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.FormQuestion;
import com.usac.jobseeker.ats.domain.model.QuestionType;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** BR-DATA-05: anonimizar vacía las respuestas y repetir el evento no hace nada más. */
class EraseApplicationAnswersServiceTest {

  @Test
  void itEmptiesTheAnswersOnceAndTheSecondDeliveryFindsNothing() {
    var store = new InMemoryApplicationAnswers();
    var candidate = new AccountId(UUID.randomUUID());
    var application = new ApplicationId(UUID.randomUUID());
    store.candidates.put(application, candidate);
    store.insertAll(
        application,
        List.of(
            new ApplicationAnswer(
                new FormQuestion(
                    0, QuestionType.TEXT, "¿Por qué?", true, List.of(), null, null, List.of()),
                List.of("porque sí"),
                AnswerSource.CANDIDATE_PROVIDED,
                Instant.EPOCH)));
    List<String> metrics = new ArrayList<>();
    var service =
        new EraseApplicationAnswersService(store, (useCase, outcome) -> metrics.add(outcome));

    service.execute(candidate);
    service.execute(candidate);

    assertThat(store.findByApplication(application))
        .extracting(ApplicationAnswer::value)
        .containsOnly(List.of());
    assertThat(metrics).containsExactly("erased", "nothing");
  }
}
