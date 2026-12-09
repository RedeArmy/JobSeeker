package com.usac.jobseeker.app.infrastructure.security;

import com.usac.jobseeker.auth.application.usecase.resolveactor.ActorResolution;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Almacén de las cuentas resueltas que {@link CachedActorResolution} recuerda entre peticiones
 * (TD-073). Va aparte para que el aviso de cambio de cuenta lo invalide sin depender del caso de
 * uso que lo lee (que depende, a su vez, de quien escribe y avisa: sería un ciclo).
 */
public class ActorCache {

  private record Entry(ActorResolution.Resolved resolution, long expiresAt) {}

  private final ActorCacheProperties properties;
  private final LongSupplier nanoClock;
  private final Map<AccountId, Entry> entries = new ConcurrentHashMap<>();

  public ActorCache(ActorCacheProperties properties, LongSupplier nanoClock) {
    this.properties = Objects.requireNonNull(properties, "properties");
    this.nanoClock = Objects.requireNonNull(nanoClock, "nanoClock");
  }

  boolean enabled() {
    return properties.enabled();
  }

  Optional<ActorResolution.Resolved> get(AccountId accountId) {
    Entry known = entries.get(accountId);
    if (known != null && nanoClock.getAsLong() - known.expiresAt() < 0) {
      return Optional.of(known.resolution());
    }
    return Optional.empty();
  }

  void put(AccountId accountId, ActorResolution.Resolved resolution) {
    if (entries.size() >= properties.maxSize()) {
      entries.clear();
    }
    entries.put(
        accountId, new Entry(resolution, nanoClock.getAsLong() + properties.ttl().toNanos()));
  }

  /** La base cambió para esta cuenta (o ya no está resuelta): se olvida lo recordado. */
  public void forget(AccountId accountId) {
    entries.remove(accountId);
  }

  int size() {
    return entries.size();
  }
}
