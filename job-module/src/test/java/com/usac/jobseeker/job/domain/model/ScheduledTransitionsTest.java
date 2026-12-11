package com.usac.jobseeker.job.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** BR-JOB-12, 14, 15, 19, 20 y 29: lo que el dominio acepta al programar. */
class ScheduledTransitionsTest {

  private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");
  private static final Duration HORIZON = Duration.ofDays(365);
  private static final JobPostingId POSTING = new JobPostingId(UUID.randomUUID());

  private static ScheduledTransition at(JobStatus from, JobStatus to, Instant when) {
    return ScheduledTransition.pending(UUID.randomUUID(), POSTING, from, to, when, NOW);
  }

  private static List<String> codes(
      ScheduledTransition candidate, List<ScheduledTransition> pending) {
    ValidationFailedException failure =
        org.junit.jupiter.api.Assertions.assertThrows(
            ValidationFailedException.class,
            () -> ScheduledTransitions.plan(candidate, pending, NOW, HORIZON));
    return failure.violations().stream().map(FieldViolation::code).toList();
  }

  // BR-JOB-12 y 14: solo cuatro pares; nunca el archivado.
  @Test
  void onlyTheFourDocumentedPairsAreSchedulable() {
    for (JobStatus from : JobStatus.values()) {
      for (JobStatus to : JobStatus.values()) {
        boolean expected =
            (from == JobStatus.DRAFT && to == JobStatus.PUBLISHED)
                || (from == JobStatus.PUBLISHED && to == JobStatus.CLOSED)
                || (from == JobStatus.CLOSED && to == JobStatus.PUBLISHED)
                || (from == JobStatus.ARCHIVED && to == JobStatus.DELETED);
        assertThat(ScheduledTransitions.isSchedulable(from, to)).isEqualTo(expected);
      }
    }
  }

  @Test
  void anUnknownPairIsRejected() {
    ScheduledTransition archive =
        at(JobStatus.CLOSED, JobStatus.ARCHIVED, NOW.plus(Duration.ofDays(1)));
    assertThat(codes(archive, List.of())).containsExactly("INVALID_PAIR");
  }

  @Test
  void aFutureDateInsideTheHorizonIsAccepted() {
    ScheduledTransition ok = at(JobStatus.DRAFT, JobStatus.PUBLISHED, NOW.plus(Duration.ofDays(2)));
    ScheduledTransitions.Plan plan = ScheduledTransitions.plan(ok, List.of(), NOW, HORIZON);
    assertThat(plan.toInsert()).isEqualTo(ok);
    assertThat(plan.toCancel()).isEmpty();
  }

  // BR-JOB-29: una fecha casi presente no es futura.
  @Test
  void aPastOrAlmostNowDateIsRejected() {
    assertThat(codes(at(JobStatus.DRAFT, JobStatus.PUBLISHED, NOW.minusSeconds(5)), List.of()))
        .containsExactly("SCHEDULE_PAST");
    assertThat(codes(at(JobStatus.DRAFT, JobStatus.PUBLISHED, NOW.plusSeconds(59)), List.of()))
        .containsExactly("SCHEDULE_PAST");
    assertThat(
            ScheduledTransitions.plan(
                    at(JobStatus.DRAFT, JobStatus.PUBLISHED, NOW.plusSeconds(60)),
                    List.of(),
                    NOW,
                    HORIZON)
                .toInsert())
        .isNotNull();
  }

  @Test
  void aDateBeyondTheHorizonIsRejected() {
    ScheduledTransition far =
        at(JobStatus.DRAFT, JobStatus.PUBLISHED, NOW.plus(HORIZON).plusSeconds(1));
    assertThat(codes(far, List.of())).containsExactly("SCHEDULE_TOO_FAR");
  }

  // BR-JOB-15: la pendiente al mismo destino se reemplaza y no cuenta como parte de la cadena.
  @Test
  void aPendingToTheSameDestinationIsReplaced() {
    ScheduledTransition old =
        at(JobStatus.CLOSED, JobStatus.PUBLISHED, NOW.plus(Duration.ofDays(9)));
    ScheduledTransition fresh =
        at(JobStatus.DRAFT, JobStatus.PUBLISHED, NOW.plus(Duration.ofDays(2)));
    ScheduledTransitions.Plan plan = ScheduledTransitions.plan(fresh, List.of(old), NOW, HORIZON);
    assertThat(plan.toCancel()).containsExactly(old.id());
  }

  // BR-JOB-19 y 20: publicar el día 2 y cerrar el día 5 es una cadena válida; al revés no.
  @Test
  void aChainMustBeChronological() {
    ScheduledTransition publish =
        at(JobStatus.DRAFT, JobStatus.PUBLISHED, NOW.plus(Duration.ofDays(2)));
    ScheduledTransition closeLater =
        at(JobStatus.PUBLISHED, JobStatus.CLOSED, NOW.plus(Duration.ofDays(5)));
    ScheduledTransition closeEarlier =
        at(JobStatus.PUBLISHED, JobStatus.CLOSED, NOW.plus(Duration.ofDays(1)));

    assertThat(ScheduledTransitions.plan(closeLater, List.of(publish), NOW, HORIZON).toInsert())
        .isEqualTo(closeLater);
    assertThat(codes(closeEarlier, List.of(publish))).containsExactly("CHAIN_ORDER");
    // Lo mismo si la que falta es la primera de la cadena.
    assertThat(codes(publish, List.of(closeEarlier))).containsExactly("CHAIN_ORDER");
  }

  @Test
  void twoAtTheSameInstantInAChainAreRejected() {
    Instant when = NOW.plus(Duration.ofDays(3));
    assertThat(
            codes(
                at(JobStatus.PUBLISHED, JobStatus.CLOSED, when),
                List.of(at(JobStatus.DRAFT, JobStatus.PUBLISHED, when))))
        .containsExactly("CHAIN_ORDER");
  }

  // BR-JOB-13: transiciones sin relación entre sí no se condicionan unas a otras.
  @Test
  void unrelatedSchedulesAreIndependent() {
    ScheduledTransition delete =
        at(JobStatus.ARCHIVED, JobStatus.DELETED, NOW.plus(Duration.ofDays(1)));
    ScheduledTransition publish =
        at(JobStatus.DRAFT, JobStatus.PUBLISHED, NOW.plus(Duration.ofDays(9)));
    assertThat(ScheduledTransitions.plan(publish, List.of(delete), NOW, HORIZON).toCancel())
        .isEmpty();
  }

  @Test
  void severalViolationsAreReportedTogether() {
    var input3 = at(JobStatus.CLOSED, JobStatus.ARCHIVED, NOW.minusSeconds(1));
    List<ScheduledTransition> input4 = List.of();
    assertThatThrownBy(() -> ScheduledTransitions.plan(input3, input4, NOW, HORIZON))
        .isInstanceOf(ValidationFailedException.class);
  }

  @Test
  void aSkippedScheduleNeedsItsReasonAndNoOtherDoes() {
    var input2 = UUID.randomUUID();
    assertThatThrownBy(
            () ->
                new ScheduledTransition(
                    input2,
                    POSTING,
                    JobStatus.DRAFT,
                    JobStatus.PUBLISHED,
                    NOW,
                    ScheduleState.SKIPPED,
                    null,
                    NOW,
                    NOW))
        .isInstanceOf(IllegalArgumentException.class);
    var input1 = UUID.randomUUID();
    assertThatThrownBy(
            () ->
                new ScheduledTransition(
                    input1,
                    POSTING,
                    JobStatus.DRAFT,
                    JobStatus.PUBLISHED,
                    NOW,
                    ScheduleState.PENDING,
                    ScheduledTransition.SkipReason.EXPIRED,
                    NOW,
                    null))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
