package com.usac.jobseeker.job.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import com.usac.jobseeker.job.domain.model.CandidateFacts;
import com.usac.jobseeker.job.domain.model.EducationLevel;
import com.usac.jobseeker.job.domain.model.LanguageProficiency;
import com.usac.jobseeker.job.domain.model.MappingSource;
import com.usac.jobseeker.job.domain.model.ProfileField;
import com.usac.jobseeker.job.domain.model.QuestionType;
import com.usac.jobseeker.job.domain.model.SalaryPeriod;
import com.usac.jobseeker.job.domain.model.SalaryRange;
import com.usac.jobseeker.job.domain.model.WorkModality;
import com.usac.jobseeker.job.domain.model.WorkSchedule;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** El valor prellenado de cada campo vinculado (tabla del TDD de job §10.9, BR-APPQ-05 y 07). */
class AnswerPrefillerTest {

  private static final CandidateFacts FACTS =
      new CandidateFacts(
          "GT",
          Set.of("GT", "SV"),
          EducationLevel.BACHELOR,
          3.4567,
          WorkModality.HYBRID,
          WorkSchedule.FULL_TIME,
          Map.of("en", LanguageProficiency.B2),
          false,
          new BigDecimal("12000.00"),
          "GTQ",
          SalaryPeriod.MONTH,
          Set.of("java", "postgresql"));
  private static final SalaryRange MONTHLY_GTQ =
      new SalaryRange(null, new BigDecimal("15000"), "GTQ", SalaryPeriod.MONTH);

  private static List<String> prefill(ProfileField field, String parameter, CandidateFacts facts) {
    return AnswerPrefiller.prefill(linked(field, parameter), facts, MONTHLY_GTQ);
  }

  private static ApplicationQuestion linked(ProfileField field, String parameter) {
    return new ApplicationQuestion(
        field.answerType(), "Pregunta", true, List.of(), field, parameter, MappingSource.MANUAL);
  }

  @Test
  void everyLinkedFieldTakesItsValueFromTheProfile() {
    assertThat(prefill(ProfileField.YEARS_OF_EXPERIENCE, null, FACTS)).containsExactly("3.5");
    assertThat(prefill(ProfileField.SKILL, "Java", FACTS)).containsExactly("true");
    assertThat(prefill(ProfileField.LANGUAGE_PROFICIENCY, "en", FACTS)).containsExactly("B2");
    assertThat(prefill(ProfileField.ACADEMIC_LEVEL, null, FACTS)).containsExactly("BACHELOR");
    assertThat(prefill(ProfileField.DESIRED_MODALITY, null, FACTS)).containsExactly("HYBRID");
    assertThat(prefill(ProfileField.PREFERRED_WORK_SCHEDULE, null, FACTS))
        .containsExactly("FULL_TIME");
    assertThat(prefill(ProfileField.RELOCATION_WILLINGNESS, null, FACTS)).containsExactly("false");
    assertThat(prefill(ProfileField.SALARY_EXPECTATION, null, FACTS)).containsExactly("12000");
    assertThat(prefill(ProfileField.COUNTRY_OF_RESIDENCE, null, FACTS)).containsExactly("GT");
    assertThat(prefill(ProfileField.WORK_AUTHORIZATION, "SV", FACTS)).containsExactly("true");
    assertThat(prefill(ProfileField.WORK_AUTHORIZATION, "US", FACTS)).containsExactly("false");
  }

  // BR-APPQ-07: sin el dato, la pregunta se hace como si no tuviera vínculo.
  @Test
  void withoutTheDatumNothingIsPrefilled() {
    for (ProfileField field : ProfileField.values()) {
      String parameter =
          switch (field.parameter()) {
            case NONE -> null;
            case SKILL -> "Java";
            case LANGUAGE -> "en";
            case COUNTRY -> "GT";
          };
      assertThat(prefill(field, parameter, CandidateFacts.NONE)).as(field.name()).isEmpty();
    }
    // Una habilidad no declarada no es un «no»: se pregunta.
    assertThat(prefill(ProfileField.SKILL, "Rust", FACTS)).isEmpty();
    assertThat(prefill(ProfileField.LANGUAGE_PROFICIENCY, "fr", FACTS)).isEmpty();
  }

  // BR-MATCH-10: la expectativa solo se prellena en la moneda y el periodo de la vacante.
  @Test
  void theSalaryIsPrefilledOnlyInTheJobsCurrencyAndPeriod() {
    ApplicationQuestion salary = linked(ProfileField.SALARY_EXPECTATION, null);
    assertThat(
            AnswerPrefiller.prefill(
                salary,
                FACTS,
                new SalaryRange(null, new BigDecimal("2000"), "USD", SalaryPeriod.MONTH)))
        .isEmpty();
    assertThat(
            AnswerPrefiller.prefill(
                salary,
                FACTS,
                new SalaryRange(null, new BigDecimal("150000"), "GTQ", SalaryPeriod.YEAR)))
        .isEmpty();
    assertThat(AnswerPrefiller.prefill(salary, FACTS, null)).isEmpty();
  }

  @Test
  void anUnlinkedQuestionIsNeverPrefilled() {
    ApplicationQuestion own =
        new ApplicationQuestion(QuestionType.TEXT, "¿Por qué?", false, null, null, null, null);
    assertThat(AnswerPrefiller.prefill(own, FACTS, MONTHLY_GTQ)).isEmpty();
  }

  // BR-APPQ-13: la huella cambia con lo que se pregunta, no con el origen de la copia.
  @Test
  void theFingerprintFollowsWhatIsAsked() {
    ApplicationQuestion why =
        new ApplicationQuestion(QuestionType.TEXT, "¿Por qué?", false, null, null, null, null);
    ApplicationQuestion copied =
        new ApplicationQuestion(
            QuestionType.TEXT,
            "¿Por qué?",
            false,
            null,
            null,
            null,
            null,
            com.usac.jobseeker.job.domain.model.QuestionOrigin.STANDARD,
            java.util.UUID.randomUUID());
    ApplicationQuestion required =
        new ApplicationQuestion(QuestionType.TEXT, "¿Por qué?", true, null, null, null, null);

    assertThat(FormFingerprint.of(List.of(why))).isEqualTo(FormFingerprint.of(List.of(copied)));
    assertThat(FormFingerprint.of(List.of(why)))
        .isNotEqualTo(FormFingerprint.of(List.of(required)))
        .isNotEqualTo(FormFingerprint.of(List.of()));
  }
}
