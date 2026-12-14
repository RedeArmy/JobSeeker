package com.usac.jobseeker.matching.domain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.usac.jobseeker.matching.domain.model.Calibration;
import com.usac.jobseeker.matching.domain.model.CandidateSignals;
import com.usac.jobseeker.matching.domain.model.DimensionResult;
import com.usac.jobseeker.matching.domain.model.ExperienceAffinities;
import com.usac.jobseeker.matching.domain.model.JobSignals;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** TD-038 (`tdd/matching-module.md` §15): solo cuentan los años relacionados con la vacante. */
class RelevantExperienceTest {

  private static final LocalDate TODAY = Signals.TODAY;
  private static final Calibration CALIBRATION = Calibration.uncalibrated("m");
  private static final JobSignals JOB = Signals.job().years(4).build();

  private static String hashOf(CandidateSignals candidate, String title) {
    return candidate.experiences().stream()
        .filter(e -> e.title().equals(title))
        .findFirst()
        .map(e -> ExperienceTexts.of(e).contentHash())
        .orElseThrow();
  }

  private static double score(CandidateSignals candidate, Map<String, Double> cosines) {
    return ProfileDimensions.experience(
            candidate, JOB, TODAY, new ExperienceAffinities(cosines), CALIBRATION::experienceWeight)
        .score();
  }

  @Test
  void theWeightIsLinearBetweenTheTwoThresholds() {
    assertThat(CALIBRATION.experienceWeight(0.10)).isZero();
    assertThat(CALIBRATION.experienceWeight(0.40)).isZero();
    assertThat(CALIBRATION.experienceWeight(0.525)).isCloseTo(0.5, within(1e-9));
    assertThat(CALIBRATION.experienceWeight(0.65)).isEqualTo(1.0);
    assertThat(CALIBRATION.experienceWeight(0.90)).isEqualTo(1.0);
  }

  @Test
  void yearsInAnotherFieldDoNotCountAndTheExplanationSaysBoth() {
    CandidateSignals candidate =
        Signals.candidate()
            .experience("Contador", LocalDate.of(2016, 1, 1), LocalDate.of(2024, 1, 1))
            .experience("Desarrollador", LocalDate.of(2024, 1, 1), null)
            .build();
    Map<String, Double> cosines =
        Map.of(hashOf(candidate, "Contador"), 0.30, hashOf(candidate, "Desarrollador"), 0.80);

    var result =
        ProfileDimensions.experience(
            candidate,
            JOB,
            TODAY,
            new ExperienceAffinities(cosines),
            CALIBRATION::experienceWeight);

    // 2,9 años relacionados de 10,9: poco más de dos tercios de los 4 que pide la vacante.
    assertThat(result.score()).isCloseTo(0.72, within(0.01));
    assertThat(result.explanation())
        .contains("Acredita 10,9 años de experiencia, 2,9 relacionados con la vacante")
        .contains("no alcanza");
    assertThat(score(candidate, Map.of())).isEqualTo(1.0);
  }

  @Test
  void anOverlappingDayCountsWithTheHighestWeightOfItsExperiences() {
    CandidateSignals candidate =
        Signals.candidate()
            .experience("Soporte", LocalDate.of(2020, 1, 1), LocalDate.of(2024, 1, 1))
            .experience("Backend", LocalDate.of(2022, 1, 1), LocalDate.of(2024, 1, 1))
            .build();
    Map<String, Double> cosines =
        Map.of(hashOf(candidate, "Soporte"), 0.525, hashOf(candidate, "Backend"), 0.70);

    double years =
        ProfileDimensions.weightedYears(
            candidate.experiences(),
            e -> CALIBRATION.experienceWeight(cosines.get(ExperienceTexts.of(e).contentHash())),
            TODAY);

    // 2020-2022 a media (1 año) y 2022-2024 entero (2 años), no 2 + 2 + 1.
    assertThat(years).isCloseTo(3.0, within(0.01));
  }

  @Test
  void anExperienceWithoutAffinityYetCountsWholeAndIsSaidToBePending() {
    CandidateSignals candidate =
        Signals.candidate()
            .experience("Contador", LocalDate.of(2016, 1, 1), LocalDate.of(2020, 1, 1))
            .experience("Nueva", LocalDate.of(2020, 1, 1), LocalDate.of(2024, 1, 1))
            .build();

    var result =
        ProfileDimensions.experience(
            candidate,
            JOB,
            TODAY,
            new ExperienceAffinities(Map.of(hashOf(candidate, "Contador"), 0.0)),
            CALIBRATION::experienceWeight);

    assertThat(result.score()).isCloseTo(1.0, within(0.01));
    assertThat(result.explanation()).contains("afinidad pendiente en 1");
  }

  // ADR-0035 D53 y D54: relacionados a la vez suman; distintos cuentan una vez y se muestran.
  @Test
  void simultaneousRelatedPositionsAddUpAndDistinctOnesAreShownApart() {
    CandidateSignals candidate =
        Signals.candidate()
            .experience("Backend", LocalDate.of(2022, 1, 1), LocalDate.of(2024, 1, 1))
            .experience("Desarrollador", LocalDate.of(2022, 1, 1), LocalDate.of(2024, 1, 1))
            .build();
    Map<String, Double> cosines =
        Map.of(hashOf(candidate, "Backend"), 0.9, hashOf(candidate, "Desarrollador"), 0.9);
    String pair =
        ExperienceAffinities.pair(hashOf(candidate, "Backend"), hashOf(candidate, "Desarrollador"));

    var alike = simultaneous(candidate, new ExperienceAffinities(cosines, Map.of(pair, 0.8)));
    var distinct = simultaneous(candidate, new ExperienceAffinities(cosines, Map.of(pair, 0.5)));
    var unknown = simultaneous(candidate, new ExperienceAffinities(cosines));

    assertThat(alike.score()).isCloseTo(1.0, within(0.01));
    assertThat(alike.explanation()).contains("4,0 relacionados").contains("suman su tiempo");
    assertThat(distinct.score()).isCloseTo(0.5, within(0.01));
    assertThat(distinct.explanation())
        .contains("Backend, 2,0 años")
        .contains("Desarrollador, 2,0 años");
    assertThat(unknown.score()).isEqualTo(distinct.score());
    // La tarjeta y la elegibilidad miran el calendario (D64).
    assertThat(ProfileDimensions.yearsOf(candidate.experiences(), TODAY))
        .isCloseTo(2.0, within(0.01));
  }

  private static DimensionResult simultaneous(
      CandidateSignals candidate, ExperienceAffinities affinities) {
    return ProfileDimensions.experience(
        candidate,
        JOB,
        TODAY,
        affinities,
        CALIBRATION::experienceWeight,
        CALIBRATION::relatedExperiences);
  }

  // Control C3: declarar una experiencia más, con cualquier afinidad, nunca baja el puntaje.
  @Test
  void addingAnExperienceNeverLowersTheScore() {
    Random random = new Random(38);
    for (int round = 0; round < 300; round++) {
      Signals.Candidate builder = Signals.candidate();
      Map<String, Double> cosines = new HashMap<>();
      int count = 1 + random.nextInt(4);
      for (int i = 0; i < count; i++) {
        LocalDate start = LocalDate.of(2010, 1, 1).plusDays(random.nextInt(5000));
        builder.experience("e" + i, start, start.plusDays(random.nextInt(2000)));
      }
      CandidateSignals before = builder.build();
      before
          .experiences()
          .forEach(e -> cosines.put(ExperienceTexts.of(e).contentHash(), random.nextDouble()));
      LocalDate start = LocalDate.of(2010, 1, 1).plusDays(random.nextInt(5000));
      CandidateSignals after =
          builder.experience("extra", start, start.plusDays(random.nextInt(2000))).build();
      Map<String, Double> withExtra = new HashMap<>(cosines);
      if (random.nextBoolean()) {
        withExtra.put(hashOf(after, "extra"), random.nextDouble());
      }

      assertThat(score(after, withExtra))
          .as("ronda %d", round)
          .isGreaterThanOrEqualTo(score(before, cosines) - 1e-9);
    }
  }

  @Test
  void theThresholdsArePartOfTheCalibrationAndItsHash() {
    Calibration other = new Calibration("m", Calibration.Kind.UNCALIBRATED, 0, 0, 0.30, 0.60);

    assertThat(other.hash()).isNotEqualTo(CALIBRATION.hash());
    assertThat(other.experienceWeight(0.45)).isCloseTo(0.5, within(1e-9));
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> new Calibration("m", Calibration.Kind.UNCALIBRATED, 0, 0, 0.6, 0.6))
        .isInstanceOf(IllegalArgumentException.class);
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> new Calibration("m", Calibration.Kind.UNCALIBRATED, 0, 0, Double.NaN, 0.6))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void theEmbeddedTextHasNoDatesAndTheMostRecentAreKeptFirst() {
    CandidateSignals.Experience old =
        new CandidateSignals.Experience("A", LocalDate.of(2010, 1, 1), null, "uno");
    CandidateSignals.Experience recent =
        new CandidateSignals.Experience("B", LocalDate.of(2020, 1, 1), null, "dos");
    CandidateSignals.Experience sameTextOtherDates =
        new CandidateSignals.Experience("A", LocalDate.of(2015, 1, 1), null, "uno");

    assertThat(ExperienceTexts.of(old).value()).isEqualTo("A. uno");
    assertThat(ExperienceTexts.of(old).contentHash())
        .isEqualTo(ExperienceTexts.of(sameTextOtherDates).contentHash());
    assertThat(ExperienceTexts.embeddable(java.util.List.of(old, recent), 1))
        .containsExactly(recent);
  }
}
