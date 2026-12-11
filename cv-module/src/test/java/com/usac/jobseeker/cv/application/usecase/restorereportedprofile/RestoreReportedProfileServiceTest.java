package com.usac.jobseeker.cv.application.usecase.restorereportedprofile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.application.usecase.hidereportedprofile.InMemoryProfileModeration;
import com.usac.jobseeker.cv.application.usecase.hidereportedprofile.ProfileModerationStorePort;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** TD-089: devolver un perfil retirado, solo un operador, auditado y avisando a `matching`. */
class RestoreReportedProfileServiceTest {

  private final AccountId operator = new AccountId(UUID.randomUUID());
  private final UUID profile = UUID.randomUUID();
  private final UUID owner = UUID.randomUUID();
  private final InMemoryProfileModeration moderation = new InMemoryProfileModeration();
  private final List<OutboxEvent> events = new ArrayList<>();
  private final List<AuditEntry> audit = new ArrayList<>();
  private final List<String> metrics = new ArrayList<>();
  private final RestoreReportedProfileService service =
      new RestoreReportedProfileService(
          account -> account.equals(operator),
          moderation,
          events::add,
          audit::add,
          (u, o) -> metrics.add(o),
          UUID::randomUUID);

  private void removed() {
    moderation.existing.put(profile, new ProfileModerationStorePort.Hidden(owner, 6));
    moderation.hidden.add(profile);
  }

  @Test
  void restoringPublishesTheDiscoverabilityEventAndAuditsWhoDidItWithoutAnyText() {
    removed();

    assertThat(service.execute(new RestoreReportedProfileCommand(operator, profile))).isTrue();

    assertThat(moderation.hidden).isEmpty();
    assertThat(events)
        .singleElement()
        .satisfies(
            e -> {
              assertThat(e.eventType()).isEqualTo("candidate.discoverability_changed");
              assertThat(e.aggregateId()).isEqualTo(profile);
              assertThat(e.payload()).contains(owner.toString());
            });
    assertThat(audit)
        .singleElement()
        .satisfies(
            a -> {
              assertThat(a.actor()).isEqualTo(operator);
              assertThat(a.action()).isEqualTo("PROFILE_RESTORED_TO_SUGGESTIONS");
              assertThat(a.targetId()).isEqualTo(profile);
              assertThat(a.details()).isEmpty();
            });
    assertThat(metrics).containsExactly("restored");
  }

  // Idempotente: repetir la orden, o un perfil que nunca se retiró, no avisa ni audita nada.
  @Test
  void aProfileThatIsNotRemovedOrDoesNotExistIsLeftAloneWithoutNoise() {
    removed();
    service.execute(new RestoreReportedProfileCommand(operator, profile));
    events.clear();
    audit.clear();

    assertThat(service.execute(new RestoreReportedProfileCommand(operator, profile))).isFalse();
    assertThat(service.execute(new RestoreReportedProfileCommand(operator, UUID.randomUUID())))
        .isFalse();

    assertThat(events).isEmpty();
    assertThat(audit).isEmpty();
  }

  @Test
  void aNonOperatorGetsANotFoundAndNothingIsTouched() {
    removed();
    var command = new RestoreReportedProfileCommand(new AccountId(UUID.randomUUID()), profile);

    assertThatThrownBy(() -> service.execute(command)).isInstanceOf(NotFoundException.class);

    assertThat(moderation.hidden).containsExactly(profile);
    assertThat(events).isEmpty();
    assertThat(audit).isEmpty();
    assertThat(metrics).containsExactly("not_operator");
  }
}
