package com.usac.jobseeker.job.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/** El formulario de postulación se valida como un todo antes de guardarse (BR-APPQ-01 a 03, 14). */
class ApplicationQuestionsTest {

  private static ApplicationQuestionDraft free(
      QuestionType type, String prompt, String... options) {
    return new ApplicationQuestionDraft(
        type, prompt, null, options.length == 0 ? null : List.of(options), null, null, null);
  }

  private static ApplicationQuestionDraft linked(
      ProfileField field, String parameter, String prompt) {
    return new ApplicationQuestionDraft(null, prompt, true, null, field, parameter, null);
  }

  private static List<FieldViolation> violationsOf(List<ApplicationQuestionDraft> drafts) {
    try {
      ApplicationQuestions.of(drafts);
    } catch (ValidationFailedException failure) {
      return failure.violations();
    }
    throw new AssertionError("se esperaba un rechazo");
  }

  @Test
  void freeQuestionsKeepTheirTypeAndCleanOptions() {
    List<ApplicationQuestion> built =
        ApplicationQuestions.of(
            List.of(
                free(QuestionType.TEXT, "  ¿Por qué te interesa?  "),
                free(QuestionType.SINGLE_CHOICE, "¿Cuándo podrías empezar?", " Ya ", "En un mes")));

    assertThat(built.get(0))
        .isEqualTo(
            new ApplicationQuestion(
                QuestionType.TEXT, "¿Por qué te interesa?", false, List.of(), null, null, null));
    assertThat(built.get(1).options()).containsExactly("Ya", "En un mes");
    assertThat(built.get(1).linked()).isFalse();
  }

  // BR-APPQ-01: la carga de archivo no lleva opciones, como las de texto, número o sí/no.
  @Test
  void aFileUploadQuestionTakesNoOptions() {
    List<ApplicationQuestion> built =
        ApplicationQuestions.of(List.of(free(QuestionType.FILE_UPLOAD, "Adjunta tu carta")));

    assertThat(built.get(0).type()).isEqualTo(QuestionType.FILE_UPLOAD);
    assertThat(built.get(0).options()).isEmpty();
    assertThat(violationsOf(List.of(free(QuestionType.FILE_UPLOAD, "Adjunta tu carta", "a", "b"))))
        .extracting(FieldViolation::field)
        .containsExactly("questions[0].options");
  }

  // BR-APPQ-14: el campo fija el tipo y la pregunta no guarda opciones propias.
  @Test
  void aLinkedQuestionTakesTheTypeOfItsFieldAndAManualSource() {
    List<ApplicationQuestion> built =
        ApplicationQuestions.of(
            List.of(
                linked(ProfileField.YEARS_OF_EXPERIENCE, null, "¿Cuántos años de experiencia?"),
                linked(ProfileField.LANGUAGE_PROFICIENCY, " EN ", "¿Qué nivel de inglés tienes?"),
                linked(ProfileField.WORK_AUTHORIZATION, "gt", "¿Puedes trabajar en Guatemala?"),
                linked(ProfileField.SKILL, " Java ", "¿Has trabajado con Java?")));

    assertThat(built)
        .extracting(ApplicationQuestion::type)
        .containsExactly(
            QuestionType.NUMBER,
            QuestionType.SINGLE_CHOICE,
            QuestionType.YES_NO,
            QuestionType.YES_NO);
    assertThat(built)
        .extracting(ApplicationQuestion::fieldParameter)
        .containsExactly(null, "en", "GT", "Java");
    assertThat(built)
        .allSatisfy(
            q -> {
              assertThat(q.mappingSource()).isEqualTo(MappingSource.MANUAL);
              assertThat(q.required()).isTrue();
            });
  }

  @Test
  void anAcceptedSuggestionKeepsItsSource() {
    var draft =
        new ApplicationQuestionDraft(
            QuestionType.YES_NO,
            "¿Te mudarías?",
            null,
            null,
            ProfileField.RELOCATION_WILLINGNESS,
            null,
            MappingSource.AI_SUGGESTED_ACCEPTED);

    assertThat(ApplicationQuestions.of(List.of(draft)).getFirst().mappingSource())
        .isEqualTo(MappingSource.AI_SUGGESTED_ACCEPTED);
  }

  @Test
  void everyMistakeIsReportedAtOnceByPosition() {
    var otherType =
        new ApplicationQuestionDraft(
            QuestionType.TEXT, "¿Años?", null, null, ProfileField.YEARS_OF_EXPERIENCE, null, null);
    var optionsOnLinked =
        new ApplicationQuestionDraft(
            null, "¿Nivel?", null, List.of("a", "b"), ProfileField.ACADEMIC_LEVEL, null, null);
    var sourceWithoutField =
        new ApplicationQuestionDraft(
            QuestionType.TEXT, "¿Algo?", null, null, null, null, MappingSource.MANUAL);
    var parameterWithoutNeed =
        new ApplicationQuestionDraft(
            null, "¿País?", null, null, ProfileField.COUNTRY_OF_RESIDENCE, "GT", null);

    List<FieldViolation> violations =
        violationsOf(
            List.of(
                free(null, "Sin tipo"),
                free(QuestionType.TEXT, " "),
                free(QuestionType.SINGLE_CHOICE, "Una sola opción", "Sí"),
                free(QuestionType.MULTIPLE_CHOICE, "Repetidas", "Sí", " sí "),
                free(QuestionType.YES_NO, "Con opciones", "a", "b"),
                otherType,
                optionsOnLinked,
                sourceWithoutField,
                parameterWithoutNeed,
                linked(ProfileField.LANGUAGE_PROFICIENCY, "xx", "¿Idioma raro?"),
                linked(ProfileField.SKILL, null, "¿Qué habilidad?")));

    assertThat(violations)
        .extracting(v -> v.field() + ":" + v.code())
        .containsExactly(
            "questions[0].type:REQUIRED",
            "questions[1].prompt:REQUIRED",
            "questions[2].options:REQUIRED",
            "questions[3].options[1]:DUPLICATE",
            "questions[3].options:REQUIRED",
            "questions[4].options:FIELD_NOT_FOR_TYPE",
            "questions[5].type:TYPE_NOT_FOR_FIELD",
            "questions[6].options:FIELD_NOT_FOR_TYPE",
            "questions[7].mappingSource:FIELD_NOT_FOR_TYPE",
            "questions[8].fieldParameter:FIELD_NOT_FOR_TYPE",
            "questions[9].fieldParameter:INVALID_LANGUAGE",
            "questions[10].fieldParameter:REQUIRED");
  }

  // Dos veces lo mismo solo confundiría al candidato: se respondería igual que la primera.
  @Test
  void repeatedPromptsAndRepeatedLinksAreRejected() {
    List<FieldViolation> violations =
        violationsOf(
            List.of(
                free(QuestionType.TEXT, "¿Por qué?"),
                free(QuestionType.TEXT, " ¿POR QUÉ? "),
                linked(ProfileField.SKILL, "Java", "¿Usas Java?"),
                linked(ProfileField.SKILL, "java", "¿Programas en Java?"),
                linked(ProfileField.SKILL, "Go", "¿Usas Go?")));

    assertThat(violations)
        .extracting(v -> v.field() + ":" + v.code())
        .containsExactly("questions[1].prompt:DUPLICATE", "questions[3].field:DUPLICATE");
  }

  @Test
  void theSizeLimitsHold() {
    List<ApplicationQuestionDraft> many = new ArrayList<>();
    for (int i = 0; i <= ApplicationQuestions.MAX; i++) {
      many.add(free(QuestionType.TEXT, "Pregunta " + i));
    }
    List<String> eleven = new ArrayList<>();
    for (int i = 0; i <= ApplicationQuestions.MAX_OPTIONS; i++) {
      eleven.add("Opción " + i);
    }
    var tooManyOptions =
        new ApplicationQuestionDraft(
            QuestionType.SINGLE_CHOICE, "¿Cuál?", null, eleven, null, null, null);
    String longPrompt =
        String.join("", Collections.nCopies(ApplicationQuestions.MAX_PROMPT + 1, "a"));

    assertThat(violationsOf(many)).extracting(FieldViolation::code).containsExactly("TOO_MANY");
    assertThat(violationsOf(List.of(tooManyOptions)))
        .extracting(FieldViolation::code)
        .containsExactly("TOO_MANY");
    assertThat(violationsOf(List.of(free(QuestionType.TEXT, longPrompt))))
        .extracting(FieldViolation::code)
        .containsExactly("TOO_LONG");
    assertThat(ApplicationQuestions.of(null)).isEmpty();
    assertThat(violationsOf(Collections.singletonList(null)))
        .extracting(FieldViolation::field)
        .containsExactly("questions[0].type");
  }

  @Test
  void aStoredQuestionNeedsItsLinkAndSourceTogether() {
    assertThatThrownBy(
            () ->
                new ApplicationQuestion(
                    QuestionType.NUMBER,
                    "¿Años?",
                    false,
                    null,
                    ProfileField.YEARS_OF_EXPERIENCE,
                    null,
                    null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  // BR-APPQ-14: cada campo tiene el formato con el que el perfil puede prellenar la respuesta.
  @Test
  void everyFieldHasTheFormatOfItsProfileValue() {
    assertThat(ProfileField.SALARY_EXPECTATION.answerType()).isEqualTo(QuestionType.NUMBER);
    assertThat(ProfileField.DESIRED_MODALITY.answerType()).isEqualTo(QuestionType.MULTIPLE_CHOICE);
    assertThat(ProfileField.COUNTRY_OF_RESIDENCE.parameter())
        .isEqualTo(ProfileField.Parameter.NONE);
    assertThat(ProfileField.WORK_AUTHORIZATION.parameter())
        .isEqualTo(ProfileField.Parameter.COUNTRY);
  }
}
