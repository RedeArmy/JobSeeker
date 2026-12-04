package com.usac.jobseeker.ats.application.usecase.notifyapplicationupdate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.support.InMemoryApplications;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.ChangeInitiator;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Qué cambios de una postulación llegan al candidato como aviso (`tdd/notifications.md` §12). */
class NotifyApplicationUpdateServiceTest {

  private static final Instant T0 = Instant.parse("2026-12-03T10:00:00Z");

  private final InMemoryApplications store = new InMemoryApplications();
  private final Set<String> processed = new HashSet<>();
  private final Set<AccountId> pilot = new HashSet<>();
  private final List<String> notified = new ArrayList<>();
  private final List<String> counted = new ArrayList<>();
  private final AccountId candidate = new AccountId(UUID.randomUUID());
  private final FeatureFlagsPort flags =
      new FeatureFlagsPort() {
        @Override
        public boolean isEnabled(String flag) {
          return false;
        }

        @Override
        public boolean isEnabledFor(String flag, AccountId account) {
          return FeatureFlags.APPLICATION_UPDATE_NOTICES.equals(flag) && pilot.contains(account);
        }
      };
  private final NotifyApplicationUpdateService service =
      new NotifyApplicationUpdateService(
          (consumer, id) -> processed.add(consumer + ":" + id),
          store,
          flags,
          (account, type) -> notified.add(account + ":" + type),
          (useCase, outcome) -> counted.add(outcome));

  private Application applied() {
    return store.put(
        Application.submit(
            new ApplicationId(UUID.randomUUID()),
            UUID.randomUUID(),
            candidate,
            UUID.randomUUID(),
            UUID.randomUUID(),
            UUID.randomUUID(),
            T0));
  }

  private NotifyApplicationUpdateResult run(UUID eventId, Application application) {
    return service.execute(new NotifyApplicationUpdateCommand(eventId, application.id()));
  }

  @Test
  void aRecruiterMoveReachesTheCandidateOnceWithAGenericNotice() {
    pilot.add(candidate);
    Application moved =
        store.put(
            applied()
                .changeStage(
                    PipelineStage.INTERVIEW, ChangeInitiator.RECRUITER, UUID.randomUUID(), T0));
    UUID event = UUID.randomUUID();

    assertThat(run(event, moved)).isEqualTo(NotifyApplicationUpdateResult.NOTIFIED);
    assertThat(run(event, moved)).isEqualTo(NotifyApplicationUpdateResult.DUPLICATE);

    assertThat(notified).containsExactly(candidate + ":APPLICATION_UPDATED");
    assertThat(counted).containsExactly("notified", "duplicate");
  }

  @Test
  void theCandidateIsNotToldAboutTheirOwnWithdrawal() {
    pilot.add(candidate);
    Application withdrawn =
        store.put(applied().withdraw(ChangeInitiator.CANDIDATE, UUID.randomUUID(), T0));

    assertThat(run(UUID.randomUUID(), withdrawn))
        .isEqualTo(NotifyApplicationUpdateResult.OWN_ACTION);
    assertThat(notified).isEmpty();
  }

  // ADR-0033: con la bandera apagada para esta cuenta no se crea ni el aviso dentro de la app.
  @Test
  void withTheFlagOffForThisAccountNothingIsCreated() {
    Application application = applied();

    assertThat(run(UUID.randomUUID(), application))
        .isEqualTo(NotifyApplicationUpdateResult.DISABLED);
    assertThat(notified).isEmpty();
  }

  @Test
  void aVanishedApplicationIsLeftAlone() {
    Application ghost =
        Application.submit(
                new ApplicationId(UUID.randomUUID()),
                UUID.randomUUID(),
                candidate,
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                T0)
            .application();

    assertThat(run(UUID.randomUUID(), ghost)).isEqualTo(NotifyApplicationUpdateResult.GONE);
    assertThat(notified).isEmpty();
  }

  @Test
  void theCollaboratorsAndTheCommandAreRequired() {
    UUID event = UUID.randomUUID();
    assertThatThrownBy(() -> new NotifyApplicationUpdateCommand(event, null))
        .hasMessageContaining("applicationId");
    assertThatThrownBy(
            () ->
                new NotifyApplicationUpdateService(null, store, flags, (a, t) -> {}, (u, o) -> {}))
        .hasMessageContaining("processedEvents");
  }
}
