package com.usac.jobseeker.ats.infrastructure.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.ats.application.support.InMemoryApplications;
import com.usac.jobseeker.ats.domain.event.ApplicationEvents;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.ChangeInitiator;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.proposeexperience.ProposeExperienceCommand;
import com.usac.jobseeker.cv.application.usecase.proposeexperience.ProposeExperienceUseCase;
import com.usac.jobseeker.job.application.usecase.getpostingemployer.PostingEmployer;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** ADR-0035 D13: contratar propone la experiencia; deshacerlo la retira. */
class HiredExperienceConsumerTest {

  private static final Instant NOW = Instant.parse("2026-12-14T10:00:00Z");

  private final InMemoryApplications applications = new InMemoryApplications();
  private final List<ProposeExperienceCommand> proposed = new ArrayList<>();
  private final List<UUID> withdrawn = new ArrayList<>();
  private final AccountId candidate = new AccountId(UUID.randomUUID());
  private final UUID company = UUID.randomUUID();

  private final HiredExperienceConsumer consumer =
      new HiredExperienceConsumer(
          applications,
          job -> Optional.of(new PostingEmployer("Backend", candidate, company)),
          id -> Optional.of("Acme"),
          new ProposeExperienceUseCase() {
            @Override
            public void propose(ProposeExperienceCommand command) {
              proposed.add(command);
            }

            @Override
            public void withdraw(UUID applicationId) {
              withdrawn.add(applicationId);
            }
          });

  @Test
  void onlyStatusChangesAreHandled() {
    assertThat(consumer.name()).isEqualTo("ats-hired-experience");
    assertThat(consumer.handles(ApplicationEvents.STATUS_CHANGED)).isTrue();
    assertThat(consumer.handles(ApplicationEvents.SUBMITTED)).isFalse();
  }

  @Test
  void aHiredApplicationProposesTheJobAndAnyOtherStatusWithdrawsIt() {
    var submitted =
        Application.submit(
            new ApplicationId(UUID.randomUUID()),
            UUID.randomUUID(),
            candidate,
            UUID.randomUUID(),
            UUID.randomUUID(),
            UUID.randomUUID(),
            NOW);
    Application active = applications.put(submitted);

    consumer.consume(event(ApplicationEvents.payload(active)));
    assertThat(withdrawn).containsExactly(active.id().value());

    applications.put(active.hire(ChangeInitiator.RECRUITER, UUID.randomUUID(), NOW));
    consumer.consume(event(ApplicationEvents.payload(active)));

    assertThat(proposed)
        .containsExactly(
            new ProposeExperienceCommand(
                candidate, active.id().value(), "Backend", "Acme", LocalDate.of(2026, 12, 14)));
  }

  @Test
  void aPayloadWithoutAnApplicationIsIgnored() {
    consumer.consume(event("{}"));

    assertThat(proposed).isEmpty();
    assertThat(withdrawn).isEmpty();
  }

  private static OutboxEvent event(String payload) {
    return new OutboxEvent(
        UUID.randomUUID(),
        ApplicationEvents.AGGREGATE_TYPE,
        UUID.randomUUID(),
        1,
        ApplicationEvents.STATUS_CHANGED,
        1,
        payload,
        null);
  }
}
