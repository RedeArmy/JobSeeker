package com.usac.jobseeker.auth.application.usecase.recordaccountcontact;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** La copia del correo al iniciar sesión (ADR-0022, decisión 2). */
class RecordAccountContactServiceTest {

  private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

  private final InMemoryAccountContacts contacts = new InMemoryAccountContacts();
  private final List<String> counted = new ArrayList<>();
  private final UseCaseMetricsPort metrics = (useCase, outcome) -> counted.add(outcome);
  private final RecordAccountContactService service =
      new RecordAccountContactService(contacts, metrics);
  private final AccountId account = new AccountId(UUID.randomUUID());

  private boolean recordLogin(String email, boolean verified, Instant at) {
    return service.execute(new RecordAccountContactCommand(account, email, verified, at));
  }

  @Test
  void theFirstLoginSavesTheAddressWithItsVerification() {
    assertThat(recordLogin("  ana@example.test ", true, T0)).isTrue();

    var saved = contacts.find(account).orElseThrow();
    assertThat(saved.email().value()).isEqualTo("ana@example.test");
    assertThat(saved.verified()).isTrue();
    assertThat(saved.sourceOccurredAt()).isEqualTo(T0);
    assertThat(counted).containsExactly("saved");
  }

  @Test
  void aLaterLoginReplacesItAndAnOlderOrRepeatedOneDoesNot() {
    recordLogin("ana@example.test", false, T0);

    assertThat(recordLogin("nueva@example.test", true, T0.plusSeconds(60))).isTrue();
    assertThat(recordLogin("vieja@example.test", false, T0.plusSeconds(30))).isFalse();
    assertThat(recordLogin("igual@example.test", false, T0.plusSeconds(60))).isFalse();

    assertThat(contacts.find(account).orElseThrow().email().value())
        .isEqualTo("nueva@example.test");
    assertThat(counted).containsExactly("saved", "saved", "unchanged", "unchanged");
  }

  @Test
  void noAddressOrAMalformedOneIsIgnoredWithoutFailingTheLogin() {
    assertThat(recordLogin(null, true, T0)).isFalse();
    assertThat(recordLogin("  ", true, T0)).isFalse();
    assertThat(recordLogin("sin arroba", true, T0)).isFalse();
    assertThat(recordLogin("a@b\r\nBcc: x@y", true, T0)).isFalse();

    assertThat(contacts.find(account)).isEmpty();
    assertThat(counted).containsExactly("no_email", "no_email", "invalid", "invalid");
  }

  @Test
  void theCommandNeverShowsTheAddress() {
    var command = new RecordAccountContactCommand(account, "secreto@example.test", true, T0);

    assertThat(command.toString()).doesNotContain("secreto").contains("verified=true");
  }

  @Test
  void collaboratorsAndTheCommandFieldsAreRequired() {
    assertThatThrownBy(() -> new RecordAccountContactService(null, metrics))
        .hasMessageContaining("contacts");
    assertThatThrownBy(() -> new RecordAccountContactService(contacts, null))
        .hasMessageContaining("metrics");
    assertThatThrownBy(() -> new RecordAccountContactCommand(null, "a@b", true, T0))
        .hasMessageContaining("account");
    assertThatThrownBy(() -> new RecordAccountContactCommand(account, "a@b", true, null))
        .hasMessageContaining("occurredAt");
  }
}
