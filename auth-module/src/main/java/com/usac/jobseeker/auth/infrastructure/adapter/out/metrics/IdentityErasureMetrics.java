package com.usac.jobseeker.auth.infrastructure.adapter.out.metrics;

import com.usac.jobseeker.auth.application.support.AccountDeletionStorePort;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import java.time.Clock;
import java.time.Duration;
import java.util.Objects;

/**
 * Los borrados de identidad que siguen pendientes en Clavaris (BR-DATA-06), para que una clave sin
 * configurar o revocada se note (ADR-0012):
 *
 * <ul>
 *   <li>`jobseeker_auth_identity_erasures_pending`: cuántas cuentas anonimizadas lo esperan;
 *   <li>`jobseeker_auth_identity_erasure_oldest_age_seconds`: desde cuándo espera la más antigua.
 * </ul>
 *
 * <p>Los medidores consultan la base al leerse, así que se guarda el valor un minuto. Sin datos
 * personales: un conteo y un tiempo.
 */
public class IdentityErasureMetrics implements MeterBinder {

  static final String PENDING = "jobseeker_auth_identity_erasures_pending";
  static final String OLDEST_AGE = "jobseeker_auth_identity_erasure_oldest_age_seconds";
  private static final Duration CACHE = Duration.ofMinutes(1);

  private final AccountDeletionStorePort accounts;
  private final Clock clock;
  private AccountDeletionStorePort.PendingErasures snapshot;
  private long readAt;

  public IdentityErasureMetrics(AccountDeletionStorePort accounts, Clock clock) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public void bindTo(MeterRegistry meters) {
    Gauge.builder(PENDING, () -> read().count())
        .description("Cuentas anonimizadas cuya identidad sigue sin borrar en Clavaris")
        .register(meters);
    Gauge.builder(OLDEST_AGE, this::oldestAgeSeconds)
        .description("Espera del borrado de identidad pendiente más antiguo")
        .baseUnit("seconds")
        .register(meters);
  }

  private double oldestAgeSeconds() {
    var oldest = read().oldestAnonymizedAt();
    return oldest == null ? 0.0 : (double) Duration.between(oldest, clock.instant()).toSeconds();
  }

  // Un raspado lee dos medidores: una sola consulta para ambos.
  private synchronized AccountDeletionStorePort.PendingErasures read() {
    long now = System.nanoTime();
    if (snapshot == null || now - readAt >= CACHE.toNanos()) {
      snapshot = accounts.pendingErasures();
      readAt = now;
    }
    return snapshot;
  }
}
