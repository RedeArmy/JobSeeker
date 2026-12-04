package com.usac.jobseeker.ats.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Las preguntas y respuestas de una solicitud de información (BR-FUP-01 a 05). */
class FollowUpRequestTest {

  private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");

  private static FollowUpRequest.ItemDraft q(
      FollowUpQuestionType type, boolean required, String... options) {
    return new FollowUpRequest.ItemDraft("¿Pregunta?", type, required, List.of(options));
  }

  private static FollowUpRequest create(FollowUpRequest.ItemDraft... drafts) {
    return FollowUpRequest.create(
        UUID.randomUUID(),
        new ApplicationId(UUID.randomUUID()),
        new AccountId(UUID.randomUUID()),
        List.of(drafts),
        NOW);
  }

  private static List<FieldViolation> violations(Runnable action) {
    try {
      action.run();
    } catch (ValidationFailedException e) {
      return e.violations();
    }
    throw new AssertionError("se esperaba un error de validación");
  }

  @Test
  void aRequestIsBornPendingWithItsQuestionsInOrder() {
    FollowUpRequest request =
        create(
            q(FollowUpQuestionType.TEXT, true),
            q(FollowUpQuestionType.SINGLE_CHOICE, false, "a", "b"));

    assertThat(request.status()).isEqualTo(FollowUpRequest.Status.PENDING);
    assertThat(request.items())
        .extracting(FollowUpItem::type)
        .containsExactly(FollowUpQuestionType.TEXT, FollowUpQuestionType.SINGLE_CHOICE);
    assertThat(request.items().get(1).options()).containsExactly("a", "b");
  }

  @Test
  void questionsAreValidatedAllTogetherAndByPosition() {
    assertThat(violations(() -> create()))
        .extracting(FieldViolation::field)
        .containsExactly("items");
    assertThat(
            violations(
                () ->
                    FollowUpRequest.create(
                        UUID.randomUUID(),
                        new ApplicationId(UUID.randomUUID()),
                        new AccountId(UUID.randomUUID()),
                        Collections.nCopies(11, q(FollowUpQuestionType.TEXT, false)),
                        NOW)))
        .extracting(FieldViolation::code)
        .containsExactly("TOO_MANY");
    assertThat(
            violations(
                () ->
                    create(
                        new FollowUpRequest.ItemDraft(" ", FollowUpQuestionType.TEXT, false, null),
                        q(FollowUpQuestionType.TEXT, false, "x"),
                        q(FollowUpQuestionType.SINGLE_CHOICE, false, "a"),
                        q(FollowUpQuestionType.MULTIPLE_CHOICE, false, "a", "a"),
                        new FollowUpRequest.ItemDraft("¿?", null, false, null))))
        .extracting(v -> v.field() + ":" + v.code())
        .containsExactly(
            "items[0].prompt:REQUIRED",
            "items[1].options:FIELD_NOT_FOR_TYPE",
            "items[2].options:REQUIRED",
            "items[3].options[1]:DUPLICATE",
            "items[3].options:REQUIRED",
            "items[4].type:REQUIRED");
  }

  @Test
  void eachTypeNormalizesItsAnswerAndAnOptionalOneMayStayEmpty() {
    FollowUpRequest request =
        create(
            q(FollowUpQuestionType.TEXT, true),
            q(FollowUpQuestionType.YES_NO, true),
            q(FollowUpQuestionType.NUMBER, true),
            q(FollowUpQuestionType.SINGLE_CHOICE, true, "a", "b"),
            q(FollowUpQuestionType.MULTIPLE_CHOICE, true, "a", "b", "c"),
            q(FollowUpQuestionType.TEXT, false));

    FollowUpRequest answered =
        request.answer(
            Map.of(
                0, List.of("  hola "),
                1, List.of("false"),
                2, List.of("12.50"),
                3, List.of("b"),
                4, List.of("c", "a")),
            NOW);

    assertThat(answered.status()).isEqualTo(FollowUpRequest.Status.ANSWERED);
    assertThat(answered.respondedAt()).isEqualTo(NOW);
    assertThat(answered.items())
        .extracting(FollowUpItem::answer)
        .containsExactly(
            List.of("hola"),
            List.of("false"),
            List.of("12.5"),
            List.of("b"),
            List.of("a", "c"),
            List.of());
    assertThat(answered.items().get(5).answeredAt()).isNull();
  }

  @Test
  void aMissingRequiredOrAnInvalidValueIsRejectedAndNothingChanges() {
    FollowUpRequest request =
        create(
            q(FollowUpQuestionType.TEXT, true),
            q(FollowUpQuestionType.YES_NO, false),
            q(FollowUpQuestionType.NUMBER, false),
            q(FollowUpQuestionType.SINGLE_CHOICE, false, "a", "b"));

    assertThat(
            violations(
                () ->
                    request.answer(
                        Map.of(
                            1, List.of("quizá"),
                            2, List.of("diez"),
                            3, List.of("c"),
                            9, List.of("x")),
                        NOW)))
        .extracting(v -> v.field() + ":" + v.code())
        .containsExactly(
            "answers[0]:REQUIRED",
            "answers[1]:INVALID_VALUE",
            "answers[2]:INVALID_VALUE",
            "answers[3]:INVALID_VALUE",
            "answers:OUT_OF_RANGE");
    assertThat(request.status()).isEqualTo(FollowUpRequest.Status.PENDING);
  }

  // BR-FUP-04: se responde una vez.
  @Test
  void anAnsweredRequestCannotBeAnsweredAgain() {
    FollowUpRequest answered = create(q(FollowUpQuestionType.TEXT, false)).answer(Map.of(), NOW);

    assertThatThrownBy(() -> answered.answer(Map.of(), NOW))
        .isInstanceOf(InvalidStateException.class);
  }
}
