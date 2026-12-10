package com.usac.jobseeker.app.infrastructure.features;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.application.features.FeatureFlagState;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/** Estados, piloto y caché de las banderas (ADR-0033), sin base de datos. */
class CachedFeatureFlagsTest {

  private static final Instant T0 = Instant.parse("2026-12-03T12:00:00Z");

  private final AtomicReference<Instant> now = new AtomicReference<>(T0);
  private final Clock clock =
      new Clock() {
        @Override
        public ZoneId getZone() {
          return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
          return this;
        }

        @Override
        public Instant instant() {
          return now.get();
        }
      };
  private final FakeStore store = new FakeStore();
  private final CachedFeatureFlags flags =
      new CachedFeatureFlags(store, Duration.ofSeconds(5), Duration.ofSeconds(5), clock);
  private final AccountId pilot = new AccountId(UUID.randomUUID());
  private final AccountId other = new AccountId(UUID.randomUUID());

  @Test
  void offIsOffForEveryoneAndOnIsOnForEveryone() {
    store.put("f", FeatureFlagState.OFF, Set.of(pilot.value()));
    assertThat(flags.isEnabled("f")).isFalse();
    assertThat(flags.isEnabledFor("f", pilot)).isFalse();

    store.put("g", FeatureFlagState.ON, Set.of());
    flags.invalidate();
    assertThat(flags.isEnabled("g")).isTrue();
    assertThat(flags.isEnabledFor("g", other)).isTrue();
  }

  @Test
  void aPilotOnlyReachesItsAccountsAndNeverAQuestionWithoutAnAccount() {
    store.put("f", FeatureFlagState.PILOT, Set.of(pilot.value()));

    assertThat(flags.isEnabledFor("f", pilot)).isTrue();
    assertThat(flags.isEnabledFor("f", other)).isFalse();
    assertThat(flags.isEnabled("f")).isFalse();
  }

  @Test
  void anUnknownFlagIsOff() {
    store.put("f", FeatureFlagState.ON, Set.of());

    assertThat(flags.isEnabled("no-existe")).isFalse();
    assertThat(flags.isEnabledFor("no-existe", pilot)).isFalse();
    assertThat(flags.stateOf("no-existe")).isEqualTo(FeatureFlagState.OFF);
  }

  @Test
  void theCacheIsReusedUntilItExpiresAndAChangeHereIsSeenAtOnce() {
    store.put("f", FeatureFlagState.OFF, Set.of());
    assertThat(flags.isEnabled("f")).isFalse();
    store.put("f", FeatureFlagState.ON, Set.of());

    now.set(T0.plusSeconds(4));
    assertThat(flags.isEnabled("f")).as("aún en caché").isFalse();
    now.set(T0.plusSeconds(5));
    assertThat(flags.isEnabled("f")).as("vencida").isTrue();

    store.put("f", FeatureFlagState.OFF, Set.of());
    flags.invalidate();
    assertThat(flags.isEnabled("f")).as("invalidada").isFalse();
    assertThat(store.loads.get()).isEqualTo(3);
  }

  @Test
  void aFailingReadKeepsTheLastKnownStateAndWithoutOneEverythingIsOff() {
    store.fails = true;
    assertThat(flags.isEnabled("f")).as("nunca se leyó").isFalse();

    store.fails = false;
    store.put("f", FeatureFlagState.ON, Set.of());
    now.set(T0.plusSeconds(10));
    assertThat(flags.isEnabled("f")).isTrue();

    store.fails = true;
    now.set(T0.plusSeconds(20));
    assertThat(flags.isEnabled("f")).as("último estado conocido").isTrue();
  }

  // TD-075: con la caché vencida y 50 hilos a la vez, solo uno va a la base y los demás reciben el
  // valor anterior sin esperar.
  @Test
  void onlyOneThreadReloadsAnExpiredCacheAndTheOthersKeepTheOldValue() throws Exception {
    store.put("f", FeatureFlagState.OFF, Set.of());
    assertThat(flags.isEnabled("f")).isFalse();
    store.put("f", FeatureFlagState.ON, Set.of());
    now.set(T0.plusSeconds(6));
    store.gate = new CountDownLatch(1);
    ExecutorService pool = Executors.newFixedThreadPool(50);
    try {
      List<Future<Boolean>> results = new ArrayList<>();
      for (int i = 0; i < 50; i++) {
        results.add(pool.submit(() -> flags.isEnabled("f")));
      }
      // Los 49 que no recargan terminan sin esperar a la base: devuelven el valor anterior.
      int old = 0;
      for (Future<Boolean> result : results) {
        try {
          if (!result.get(1, TimeUnit.SECONDS)) {
            old++;
          }
        } catch (java.util.concurrent.TimeoutException reloading) {
          // el único hilo que recarga sigue esperando la compuerta
        }
      }
      store.gate.countDown();
      assertThat(old).as("hilos que no esperaron").isEqualTo(49);
    } finally {
      pool.shutdown();
      assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
    }
    assertThat(store.loads.get()).as("una lectura inicial y una recarga").isEqualTo(2);
    assertThat(flags.isEnabled("f")).isTrue();
  }

  // TD-075: con la base caída no se reintenta en cada consulta, sino una vez por ventana.
  @Test
  void aFailingReadIsNotRetriedUntilTheBackoffEnds() {
    store.put("f", FeatureFlagState.ON, Set.of());
    assertThat(flags.isEnabled("f")).isTrue();
    store.fails = true;
    now.set(T0.plusSeconds(6));
    int before = store.loads.get();

    for (int i = 0; i < 20; i++) {
      assertThat(flags.isEnabled("f")).as("último estado conocido").isTrue();
    }
    assertThat(store.loads.get() - before).as("un intento en la ventana").isEqualTo(1);

    now.set(T0.plusSeconds(12));
    assertThat(flags.isEnabled("f")).isTrue();
    assertThat(store.loads.get() - before).as("otro intento al acabar la ventana").isEqualTo(2);
  }

  private static final class FakeStore implements FeatureFlagStore {
    final Map<String, Flag> flags = new HashMap<>();
    final AtomicInteger loads = new AtomicInteger();
    volatile boolean fails;
    volatile CountDownLatch gate;

    void put(String name, FeatureFlagState state, Set<UUID> pilots) {
      flags.put(name, new Flag(name, state, "d", pilots, T0));
    }

    @Override
    public Map<String, Flag> loadAll() {
      loads.incrementAndGet();
      CountDownLatch pending = gate;
      if (pending != null) {
        try {
          pending.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
        }
      }
      if (fails) {
        throw new IllegalStateException("base caída");
      }
      return Map.copyOf(flags);
    }

    @Override
    public boolean setState(String name, FeatureFlagState state) {
      return false;
    }

    @Override
    public boolean addAccount(String name, UUID account) {
      return false;
    }

    @Override
    public boolean removeAccount(String name, UUID account) {
      return false;
    }
  }
}
