package com.usac.jobseeker.auth.application.usecase.recordaccountcontact;

import com.usac.jobseeker.auth.application.support.AccountContactStorePort;
import com.usac.jobseeker.auth.domain.model.ContactEmail;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class RecordAccountContactService implements RecordAccountContactUseCase {

  private static final String USE_CASE = "record_account_contact";

  private final AccountContactStorePort contacts;
  private final UseCaseMetricsPort metrics;

  public RecordAccountContactService(AccountContactStorePort contacts, UseCaseMetricsPort metrics) {
    this.contacts = Objects.requireNonNull(contacts, "contacts");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional
  public boolean execute(RecordAccountContactCommand command) {
    String raw = command.email();
    if (raw == null || raw.isBlank()) {
      metrics.count(USE_CASE, "no_email");
      return false;
    }
    ContactEmail email;
    try {
      email = new ContactEmail(raw.strip());
    } catch (IllegalArgumentException _) {
      // Un correo mal formado nunca mejorará con reintentos y no debe romper el inicio de sesión.
      metrics.count(USE_CASE, "invalid");
      return false;
    }
    boolean changed =
        contacts.saveIfNewer(command.account(), email, command.verified(), command.occurredAt());
    metrics.count(USE_CASE, changed ? "saved" : "unchanged");
    return changed;
  }
}
