package com.usac.jobseeker.app.infrastructure.features;

import com.usac.jobseeker.common.application.features.FeatureFlagState;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * El puerto de banderas con una caché corta en memoria (ADR-0033, decisión 4). Si la base falla se
 * conserva el último estado conocido; si nunca se leyó, todo está apagado, que es lo seguro para
 * una función que aún se valida.
 *
 * <p>TD-075: al vencer la caché recarga un solo hilo y los demás siguen con el valor anterior (sin
 * valor anterior esperan la primera carga, porque devolver «todo apagado» sería un estado falso), y
 * tras un fallo de la base no se reintenta durante `failureBackoff`: sin esto, con la base caída
 * cada consulta de una bandeja en una ruta caliente sería una consulta a la base que falla.
 */
class CachedFeatureFlags implements FeatureFlagsPort {

  private static final Logger LOG = LoggerFactory.getLogger(CachedFeatureFlags.class);

  private final FeatureFlagStore store;
  private final Duration ttl;
  private final Duration failureBackoff;
  private final Clock clock;
  private final ReentrantLock reload = new ReentrantLock();
  private final AtomicReference<Instant> failedAt = new AtomicReference<>();
  private final AtomicReference<Snapshot> snapshot = new AtomicReference<>();
  private final Set<String> warnedUnknown = ConcurrentHashMap.newKeySet();

  private record Snapshot(Map<String, FeatureFlagStore.Flag> flags, Instant loadedAt) {}

  CachedFeatureFlags(FeatureFlagStore store, Duration ttl, Duration failureBackoff, Clock clock) {
    this.store = Objects.requireNonNull(store, "store");
    this.ttl = Objects.requireNonNull(ttl, "ttl");
    this.failureBackoff = Objects.requireNonNull(failureBackoff, "failureBackoff");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public boolean isEnabled(String flag) {
    return flag(flag).map(f -> f.state() == FeatureFlagState.ON).orElse(false);
  }

  @Override
  public boolean isEnabledFor(String flag, AccountId account) {
    return flag(flag)
        .map(
            f ->
                f.state() == FeatureFlagState.ON
                    || (f.state() == FeatureFlagState.PILOT
                        && f.pilotAccounts().contains(account.value())))
        .orElse(false);
  }

  /** El estado que ve esta instancia ahora mismo, para la métrica; `OFF` si no se conoce. */
  FeatureFlagState stateOf(String flag) {
    return flag(flag).map(FeatureFlagStore.Flag::state).orElse(FeatureFlagState.OFF);
  }

  /** Tras un cambio desde esta instancia: que se vea al momento y no al vencer la caché. */
  void invalidate() {
    snapshot.set(null);
  }

  private Optional<FeatureFlagStore.Flag> flag(String name) {
    Map<String, FeatureFlagStore.Flag> flags = current();
    FeatureFlagStore.Flag found = flags.get(name);
    if (found == null && !flags.isEmpty() && warnedUnknown.add(name)) {
      LOG.warn(
          "event=feature_flag_unknown flag={} Bandera desconocida: se trata como apagada", name);
    }
    return Optional.ofNullable(found);
  }

  private Map<String, FeatureFlagStore.Flag> current() {
    Snapshot cached = snapshot.get();
    Instant now = clock.instant();
    if (cached != null && now.isBefore(cached.loadedAt().plus(ttl))) {
      return cached.flags();
    }
    Instant failure = failedAt.get();
    if (failure != null && now.isBefore(failure.plus(failureBackoff))) {
      return cached == null ? Map.of() : cached.flags();
    }
    if (cached != null) {
      // Con un valor anterior que servir, solo uno recarga y los demás no esperan.
      if (!reload.tryLock()) {
        return cached.flags();
      }
    } else {
      reload.lock();
    }
    try {
      return reloadLocked(cached);
    } finally {
      reload.unlock();
    }
  }

  // PMD.AvoidCatchingGenericException: cualquier fallo de lectura (red, base caída) significa lo
  // mismo, conservar lo último que se supo; una función no debe encenderse ni apagarse por un
  // fallo. PMD.CompareObjectsWithEquals: `latest != before` pregunta por la identidad de la
  // instantánea (si otro hilo publicó una nueva), no por su contenido, que puede ser igual.
  @SuppressWarnings({"PMD.AvoidCatchingGenericException", "PMD.CompareObjectsWithEquals"})
  private Map<String, FeatureFlagStore.Flag> reloadLocked(Snapshot before) {
    // Quien esperaba el cerrojo puede encontrar la carga ya hecha por otro hilo.
    Snapshot latest = snapshot.get();
    Instant now = clock.instant();
    if (latest != null && latest != before && now.isBefore(latest.loadedAt().plus(ttl))) {
      return latest.flags();
    }
    try {
      Snapshot fresh = new Snapshot(Map.copyOf(store.loadAll()), now);
      snapshot.set(fresh);
      failedAt.set(null);
      return fresh.flags();
    } catch (RuntimeException e) {
      failedAt.set(now);
      LOG.warn(
          "event=feature_flags_unavailable reason={} Se conserva el último estado conocido",
          e.getClass().getSimpleName());
      return latest == null ? Map.of() : latest.flags();
    }
  }
}
