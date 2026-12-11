package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.cancelscheduledjobpostingtransition.CancelScheduledJobPostingTransitionUseCase;
import com.usac.jobseeker.job.application.usecase.schedulejobpostingtransition.ScheduleJobPostingTransitionCommand;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.domain.model.ScheduledTransition;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** La traducción del cuerpo a la orden y de la programación a la respuesta; sin reglas propias. */
class ScheduledTransitionsControllerTest {

  private static final Instant AT = Instant.parse("2026-12-20T14:00:00Z");

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final UUID postingId = UUID.randomUUID();
  private final List<Object> received = new ArrayList<>();
  private final ScheduledTransition sample =
      ScheduledTransition.pending(
          UUID.randomUUID(),
          new JobPostingId(postingId),
          JobStatus.DRAFT,
          JobStatus.PUBLISHED,
          AT,
          Instant.EPOCH);

  private final ScheduledTransitionsController api =
      new ScheduledTransitionsController(
          command -> {
            received.add(command);
            return sample;
          },
          received::add,
          (owner, id) -> List.of(sample));

  @Test
  void schedulingTranslatesTheBodyAndTakesTheAccountFromTheToken() {
    var made =
        api.create(
            principal,
            postingId.toString(),
            new ScheduledTransitionsController.Request("DRAFT", "PUBLISHED", AT.toString()));

    assertThat(made.to()).isEqualTo("PUBLISHED");
    assertThat(made.state()).isEqualTo("PENDING");
    assertThat(received)
        .containsExactly(
            new ScheduleJobPostingTransitionCommand(
                new AccountId(caller),
                new JobPostingId(postingId),
                JobStatus.DRAFT,
                JobStatus.PUBLISHED,
                AT));
  }

  @Test
  void listingMapsEveryField() {
    assertThat(api.scheduled(principal, postingId.toString()))
        .singleElement()
        .satisfies(
            item -> {
              assertThat(item.from()).isEqualTo("DRAFT");
              assertThat(item.scheduledAt()).isEqualTo(AT);
              assertThat(item.skipReason()).isNull();
            });
  }

  @Test
  void cancellingSendsTheThreeIdentifiers() {
    UUID schedule = UUID.randomUUID();

    api.remove(principal, postingId.toString(), schedule.toString());

    assertThat(received)
        .containsExactly(
            new CancelScheduledJobPostingTransitionUseCase.Command(
                new AccountId(caller), new JobPostingId(postingId), schedule));
  }

  @Test
  void aMalformedStatusOrInstantIsAValidationError() {
    var badStatus = new ScheduledTransitionsController.Request("NOPE", "PUBLISHED", AT.toString());
    var badInstant = new ScheduledTransitionsController.Request("DRAFT", "PUBLISHED", "mañana");
    var missing = new ScheduledTransitionsController.Request(null, null, null);
    String id = postingId.toString();

    assertThatThrownBy(() -> api.create(principal, id, badStatus))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> api.create(principal, id, badInstant))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> api.create(principal, id, missing))
        .isInstanceOf(ValidationFailedException.class);
  }

  @Test
  void anIdentifierThatIsNotAUuidIsNotFound() {
    var input1 = postingId.toString();
    assertThatThrownBy(() -> api.remove(principal, input1, "no-es-uuid"))
        .isInstanceOf(NotFoundException.class);
  }
}
