package com.usac.jobseeker.ats.application.usecase.eraseapplicationnotes;

import com.usac.jobseeker.ats.application.support.ApplicationNotesStorePort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Las notas hablan de una
 * persona: al anonimizarla el texto se vacía y la fila queda con sus fechas. Idempotente: una
 * segunda entrega del evento no encuentra texto que vaciar.
 */
public class EraseApplicationNotesService implements EraseApplicationNotesUseCase {

  private static final String USE_CASE = "erase_application_notes";

  private final ApplicationNotesStorePort notes;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;

  public EraseApplicationNotesService(
      ApplicationNotesStorePort notes, UseCaseMetricsPort metrics, Clock clock) {
    this.notes = Objects.requireNonNull(notes, "notes");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public void execute(AccountId candidate) {
    metrics.count(
        USE_CASE, notes.eraseNotesOf(candidate, clock.instant()) > 0 ? "erased" : "nothing");
  }
}
