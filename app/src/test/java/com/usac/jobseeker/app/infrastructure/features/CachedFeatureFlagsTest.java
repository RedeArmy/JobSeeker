package com.usac.jobseeker.app.infrastructure.features;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.application.features.FeatureFlagState;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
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
      new CachedFeatureFlags(store, Duration.ofSeconds(5), clock);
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

  private static final class FakeStore implements FeatureFlagStore {
    final Map<String, Flag> flags = new HashMap<>();
    final AtomicInteger loads = new AtomicInteger();
    boolean fails;

    void put(String name, FeatureFlagState state, Set<UUID> pilots) {
      flags.put(name, new Flag(name, state, "d", pilots, T0));
    }

    @Override
    public Map<String, Flag> loadAll() {
      loads.incrementAndGet();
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
