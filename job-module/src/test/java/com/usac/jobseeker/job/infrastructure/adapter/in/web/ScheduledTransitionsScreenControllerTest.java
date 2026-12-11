package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.job.application.usecase.cancelscheduledjobpostingtransition.CancelScheduledJobPostingTransitionUseCase;
import com.usac.jobseeker.job.application.usecase.schedulejobpostingtransition.ScheduleJobPostingTransitionCommand;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.domain.model.ScheduleState;
import com.usac.jobseeker.job.domain.model.ScheduledTransition;
import com.usac.jobseeker.job.infrastructure.config.JobProperties;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ConcurrentModel;
import org.springframework.ui.Model;

/** El panel: la hora se lee en la zona configurada y los errores se traducen a texto propio. */
class ScheduledTransitionsScreenControllerTest {

  private static final String PANEL = "job/scheduled-transitions :: panel";

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final String posting = UUID.randomUUID().toString();
  private final List<Object> received = new ArrayList<>();
  private final List<ScheduledTransition> stored = new ArrayList<>();
  private RuntimeException failure;

  private final JobProperties properties =
      new JobProperties(
          null, null, null, new JobProperties.Scheduling(365, 24, 100, "America/Guatemala"));
  private final ScheduledTransitionsScreenController screen =
      new ScheduledTransitionsScreenController(
          command -> {
            received.add(command);
            if (failure != null) {
              throw failure;
            }
            return null;
          },
          received::add,
          (owner, id) -> stored,
          properties);

  private ScheduledTransition row(ScheduleState state, ScheduledTransition.SkipReason reason) {
    return new ScheduledTransition(
        UUID.randomUUID(),
        new JobPostingId(UUID.fromString(posting)),
        JobStatus.PUBLISHED,
        JobStatus.CLOSED,
        Instant.parse("2026-12-20T20:00:00Z"),
        state,
        reason,
        Instant.EPOCH,
        state == ScheduleState.PENDING ? null : Instant.EPOCH);
  }

  @Test
  void theLocalTimeIsReadInTheConfiguredZoneAndSentAsAnInstant() {
    Model model = new ConcurrentModel();

    String view = screen.create(principal, posting, "PUBLISHED>CLOSED", "2026-12-20T14:00", model);

    assertThat(view).isEqualTo(PANEL);
    // Guatemala es UTC−6 todo el año: las 14:00 locales son las 20:00 UTC.
    assertThat(received)
        .singleElement()
        .isInstanceOf(ScheduleJobPostingTransitionCommand.class)
        .extracting(c -> ((ScheduleJobPostingTransitionCommand) c).scheduledAt())
        .isEqualTo(Instant.parse("2026-12-20T20:00:00Z"));
    assertThat(model.getAttribute("error")).isNull();
  }

  @Test
  void anUnreadableChoiceAsksToFixItWithoutCallingTheUseCase() {
    for (String[] bad :
        new String[][] {
          {null, "2026-12-20T14:00"},
          {"DRAFT>ARCHIVED", "2026-12-20T14:00"},
          {"PUBLISHED>CLOSED", null},
          {"PUBLISHED>CLOSED", "mañana"}
        }) {
      Model model = new ConcurrentModel();
      screen.create(principal, posting, bad[0], bad[1], model);
      assertThat(model.getAttribute("error")).isNotNull();
    }
    assertThat(received).isEmpty();
  }

  @Test
  void aRefusedScheduleShowsItsOwnTextForEachKnownCode() {
    for (String code :
        List.of("SCHEDULE_PAST", "SCHEDULE_TOO_FAR", "CHAIN_ORDER", "INVALID_PAIR")) {
      failure = new ValidationFailedException(List.of(new FieldViolation("scheduledAt", code)));
      Model model = new ConcurrentModel();

      screen.create(principal, posting, "PUBLISHED>CLOSED", "2026-12-20T14:00", model);

      assertThat(model.getAttribute("error")).asString().isNotBlank().doesNotContain(code);
    }
  }

  @Test
  void thePanelListsEveryStateWithItsOwnText() {
    stored.add(row(ScheduleState.PENDING, null));
    stored.add(row(ScheduleState.EXECUTED, null));
    stored.add(row(ScheduleState.CANCELLED, null));
    for (ScheduledTransition.SkipReason reason : ScheduledTransition.SkipReason.values()) {
      stored.add(row(ScheduleState.SKIPPED, reason));
    }
    Model model = new ConcurrentModel();

    assertThat(screen.panel(principal, posting, model)).isEqualTo(PANEL);

    @SuppressWarnings("unchecked")
    List<ScheduledTransitionsScreenController.Row> rows =
        (List<ScheduledTransitionsScreenController.Row>) model.getAttribute("schedules");
    assertThat(rows).hasSize(3 + ScheduledTransition.SkipReason.values().length);
    assertThat(rows.getFirst().pending()).isTrue();
    assertThat(rows.getFirst().when()).endsWith("14:00");
    assertThat(rows.getFirst().what()).isEqualTo("Cerrar la vacante");
    assertThat(rows).filteredOn(r -> r.state().startsWith("Omitida")).hasSize(6);
  }

  @Test
  void cancellingSendsTheIdentifiersAndAMalformedOneIsNotFound() {
    UUID schedule = UUID.randomUUID();
    screen.remove(principal, posting, schedule.toString(), new ConcurrentModel());

    assertThat(received)
        .singleElement()
        .isInstanceOf(CancelScheduledJobPostingTransitionUseCase.Command.class);
    var input1 = new ConcurrentModel();
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> screen.remove(principal, posting, "no-es-uuid", input1))
        .isInstanceOf(NotFoundException.class);
  }
}
