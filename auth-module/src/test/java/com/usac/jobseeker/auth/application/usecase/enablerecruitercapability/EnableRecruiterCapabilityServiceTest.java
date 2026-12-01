package com.usac.jobseeker.auth.application.usecase.enablerecruitercapability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** BR-ACCT-09: la capacidad se concede al pedirla, sin verificar, una sola vez. */
class EnableRecruiterCapabilityServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

  private final AccountId account = new AccountId(UUID.randomUUID());
  private final List<Instant> enabledAt = new ArrayList<>();
  private final List<AuditEntry> audited = new ArrayList<>();
  private final List<String> outcomes = new ArrayList<>();
  private boolean first = true;
  private Optional<RecruiterVerification> verification =
      Optional.of(RecruiterVerification.UNVERIFIED);

  private final EnableRecruiterCapabilityService service =
      new EnableRecruiterCapabilityService(
          (id, now) -> {
            enabledAt.add(now);
            return first;
          },
          id -> verification,
          audited::add,
          (useCase, outcome) -> outcomes.add(outcome),
          Clock.fixed(NOW, ZoneOffset.UTC));

  private EnableRecruiterCapabilityResult enable() {
    return service.execute(new EnableRecruiterCapabilityCommand(account));
  }

  @Test
  void theFirstRequestGrantsItUnverifiedAndIsAudited() {
    var result = enable();

    assertThat(result.changed()).isTrue();
    assertThat(result.verification()).isEqualTo(RecruiterVerification.UNVERIFIED);
    assertThat(enabledAt).containsExactly(NOW);
    assertThat(audited)
        .singleElement()
        .satisfies(
            e -> {
              assertThat(e.action()).isEqualTo("RECRUITER_CAPABILITY_ENABLED");
              assertThat(e.actor()).isEqualTo(account);
              assertThat(e.targetId()).isEqualTo(account.value());
            });
    assertThat(outcomes).containsExactly("enabled");
  }

  @Test
  void askingAgainChangesNothingAndReportsTheCurrentTrust() {
    first = false;
    verification = Optional.of(RecruiterVerification.SUSPENDED);

    var result = enable();

    assertThat(result.changed()).isFalse();
    assertThat(result.verification()).isEqualTo(RecruiterVerification.SUSPENDED);
    assertThat(audited).isEmpty();
    assertThat(outcomes).containsExactly("unchanged");
  }

  @Test
  void anAccountThatIsNotActiveCannotGetIt() {
    first = false;
    verification = Optional.empty();

    assertThatThrownBy(this::enable).isInstanceOf(InvalidStateException.class);
    assertThat(audited).isEmpty();
    assertThat(outcomes).containsExactly("not_active");
  }
}
