package com.usac.jobseeker.app.infrastructure.resilience;

import com.usac.jobseeker.common.application.resilience.DependencyGuard;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * Medidores de un protector de dependencia (TD-074, NFR-OBS): rechazos por motivo, llamadas en
 * curso y si el circuito está abierto. Los nombres son estables porque los usan las alertas.
 */
public final class GuardMeters {

  private static final String TAG_DEPENDENCY = "dependency";

  private GuardMeters() {}

  /** Crea el protector y registra sus medidores. */
  public static DependencyGuard register(
      MeterRegistry meters, String dependency, DependencyGuard.Settings settings) {
    boolean[] open = {false};
    DependencyGuard guard =
        new DependencyGuard(
            dependency,
            settings,
            System::nanoTime,
            new DependencyGuard.Listener() {
              @Override
              public void rejected(DependencyGuard.Reason reason) {
                meters
                    .counter(
                        "jobseeker_dependency_rejected_total",
                        TAG_DEPENDENCY,
                        dependency,
                        "reason",
                        reason.name().toLowerCase(java.util.Locale.ROOT))
                    .increment();
              }

              @Override
              public void circuitChanged(boolean isOpen) {
                open[0] = isOpen;
              }
            });
    Gauge.builder("jobseeker_dependency_in_flight", guard, DependencyGuard::inFlight)
        .description("Llamadas en curso a una dependencia externa (TD-074)")
        .tag(TAG_DEPENDENCY, dependency)
        .register(meters);
    Gauge.builder("jobseeker_dependency_circuit_open", guard, g -> g.isOpen() ? 1 : 0)
        .description("1 si el cortacircuitos de la dependencia está abierto (TD-074)")
        .tag(TAG_DEPENDENCY, dependency)
        .register(meters);
    return guard;
  }
}
