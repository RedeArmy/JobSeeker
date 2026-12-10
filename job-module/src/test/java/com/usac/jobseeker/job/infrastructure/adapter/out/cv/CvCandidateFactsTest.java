package com.usac.jobseeker.job.infrastructure.adapter.out.cv;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.usac.jobseeker.cv.application.usecase.getprofilesnapshot.ProfileSnapshot;
import com.usac.jobseeker.job.domain.model.CandidateFacts;
import com.usac.jobseeker.job.domain.model.EducationLevel;
import com.usac.jobseeker.job.domain.model.LanguageProficiency;
import com.usac.jobseeker.job.domain.model.SalaryPeriod;
import com.usac.jobseeker.job.domain.model.WorkModality;
import com.usac.jobseeker.job.domain.model.WorkSchedule;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** La traducción del perfil de `cv` a los datos que miran las reglas (TDD de job §10.6). */
class CvCandidateFactsTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 4);

  private static ProfileSnapshot.Experience job(LocalDate from, LocalDate to) {
    return new ProfileSnapshot.Experience("Dev", from, to, null);
  }

  private static ProfileSnapshot snapshot(
      List<ProfileSnapshot.Experience> experiences,
      List<ProfileSnapshot.Education> education,
      ProfileSnapshot.Salary salary) {
    return new ProfileSnapshot(
        UUID.randomUUID(),
        UUID.randomUUID(),
        true,
        1,
        1,
        null,
        "GT",
        "REMOTE",
        "PART_TIME",
        true,
        salary,
        experiences,
        education,
        List.of(),
        List.of(),
        List.of(),
        List.of(new ProfileSnapshot.Language("en", "C1")),
        List.of("GT", "US"));
  }

  // Dos empleos a la vez no cuentan doble, y uno contenido en otro no suma nada.
  @Test
  void overlappingExperiencesAreCountedOnce() {
    double years =
        CvCandidateFacts.yearsOf(
            List.of(
                job(LocalDate.of(2020, 1, 1), LocalDate.of(2022, 1, 1)),
                job(LocalDate.of(2021, 1, 1), LocalDate.of(2023, 1, 1)),
                job(LocalDate.of(2021, 6, 1), LocalDate.of(2021, 9, 1)),
                job(LocalDate.of(2024, 12, 4), null)),
            TODAY);

    assertThat(years).isCloseTo(5.0, within(0.01));
  }

  @Test
  void aFutureEndDateNeverCountsBeyondToday() {
    double years =
        CvCandidateFacts.yearsOf(List.of(job(TODAY.minusYears(1), TODAY.plusYears(30))), TODAY);

    assertThat(years).isCloseTo(1.0, within(0.01));
  }

  @Test
  void onlyFinishedStudiesCountAndTheHighestWins() {
    CandidateFacts facts =
        CvCandidateFacts.facts(
            snapshot(
                List.of(),
                List.of(
                    new ProfileSnapshot.Education("Ing.", "BACHELOR", LocalDate.of(2020, 1, 1)),
                    new ProfileSnapshot.Education("Maestría", "MASTERS", LocalDate.of(2027, 1, 1)),
                    new ProfileSnapshot.Education("Doctorado", "DOCTORATE", null)),
                null),
            TODAY);

    assertThat(facts.highestCompletedLevel()).isEqualTo(EducationLevel.BACHELOR);
    assertThat(facts.yearsOfExperience()).as("sin experiencias no hay dato").isNull();
    assertThat(facts.salaryMin()).isNull();
    assertThat(facts.salaryCurrency()).isNull();
  }

  @Test
  void everyOtherFactIsCopiedAndTheSalaryFloorIsTheMinimumOrElseTheMaximum() {
    CandidateFacts withMin =
        CvCandidateFacts.facts(
            snapshot(
                List.of(),
                List.of(),
                new ProfileSnapshot.Salary(
                    new BigDecimal("8000"), new BigDecimal("9000"), "GTQ", "MONTH")),
            TODAY);
    CandidateFacts onlyMax =
        CvCandidateFacts.facts(
            snapshot(
                List.of(),
                List.of(),
                new ProfileSnapshot.Salary(null, new BigDecimal("9000"), "GTQ", "YEAR")),
            TODAY);

    assertThat(withMin.salaryMin()).isEqualByComparingTo("8000");
    assertThat(withMin.salaryPeriod()).isEqualTo(SalaryPeriod.MONTH);
    assertThat(onlyMax.salaryMin()).isEqualByComparingTo("9000");
    assertThat(onlyMax.salaryPeriod()).isEqualTo(SalaryPeriod.YEAR);
    assertThat(withMin.countryOfResidence()).isEqualTo("GT");
    assertThat(withMin.workAuthorizations()).containsExactlyInAnyOrder("GT", "US");
    assertThat(withMin.desiredModality()).isEqualTo(WorkModality.REMOTE);
    assertThat(withMin.preferredSchedule()).isEqualTo(WorkSchedule.PART_TIME);
    assertThat(withMin.languages()).containsEntry("en", LanguageProficiency.C1);
    assertThat(withMin.relocationWillingness()).isTrue();
  }
}
