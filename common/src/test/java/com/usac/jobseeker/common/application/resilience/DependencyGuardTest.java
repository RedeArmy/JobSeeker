package com.usac.jobseeker.common.application.resilience;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.application.resilience.DependencyGuard.Reason;
import com.usac.jobseeker.common.application.resilience.DependencyGuard.Rejected;
import com.usac.jobseeker.common.application.resilience.DependencyGuard.Settings;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/** TD-074: mamparo y cortacircuitos, con reloj controlado y sin esperas reales. */
class DependencyGuardTest {

  private static final long SECOND = Duration.ofSeconds(1).toNanos();

  private final AtomicLong nanos = new AtomicLong(1_000L * SECOND);
  private final List<Reason> rejections = new ArrayList<>();
  private final List<Boolean> circuitChanges = new ArrayList<>();

  private DependencyGuard guard(int maxConcurrent, int threshold) {
    return new DependencyGuard(
        "dep",
        new Settings(maxConcurrent, threshold, Duration.ofSeconds(10)),
        nanos::get,
        new DependencyGuard.Listener() {
          @Override
          public void rejected(Reason reason) {
            rejections.add(reason);
          }

          @Override
          public void circuitChanged(boolean open) {
            circuitChanges.add(open);
          }
        });
  }

  private static String fail() {
    throw new IllegalStateException("caído");
  }

  @Test
  void passesTheResultThroughWhenEverythingIsFine() {
    assertThat(guard(2, 3).call(() -> "ok")).isEqualTo("ok");
  }

  @Test
  void rejectsAtOnceWhenTheBulkheadIsFull() throws Exception {
    DependencyGuard guard = guard(1, 5);
    CountDownLatch inside = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    ExecutorService pool = Executors.newSingleThreadExecutor();
    try {
      Future<String> slow =
          pool.submit(
              () ->
                  guard.call(
                      () -> {
                        inside.countDown();
                        await(release);
                        return "lenta";
                      }));
      assertThat(inside.await(5, TimeUnit.SECONDS)).isTrue();
      assertThat(guard.inFlight()).isEqualTo(1);

      assertThatThrownBy(() -> guard.call(() -> "otra"))
          .isInstanceOfSatisfying(
              Rejected.class, r -> assertThat(r.reason()).isEqualTo(Reason.BULKHEAD_FULL));

      release.countDown();
      assertThat(slow.get(5, TimeUnit.SECONDS)).isEqualTo("lenta");
      assertThat(guard.inFlight()).isZero();
      assertThat(guard.call(() -> "libre")).as("el hueco se liberó").isEqualTo("libre");
    } finally {
      pool.shutdownNow();
    }
    assertThat(rejections).containsExactly(Reason.BULKHEAD_FULL);
  }

  @Test
  void opensAfterConsecutiveFailuresAndRejectsWithoutCalling() {
    DependencyGuard guard = guard(2, 3);
    for (int i = 0; i < 3; i++) {
      assertThatThrownBy(() -> guard.call(DependencyGuardTest::fail))
          .isInstanceOf(IllegalStateException.class);
    }
    assertThat(guard.isOpen()).isTrue();
    assertThat(circuitChanges).containsExactly(true);

    int[] calls = {0};
    assertThatThrownBy(() -> guard.call(() -> "x" + calls[0]++))
        .isInstanceOfSatisfying(
            Rejected.class, r -> assertThat(r.reason()).isEqualTo(Reason.CIRCUIT_OPEN));
    assertThat(calls[0]).as("la acción no se ejecutó").isZero();
  }

  @Test
  void aSuccessResetsTheConsecutiveCount() {
    DependencyGuard guard = guard(2, 3);
    for (int i = 0; i < 2; i++) {
      assertThatThrownBy(() -> guard.call(DependencyGuardTest::fail))
          .isInstanceOf(RuntimeException.class);
    }
    guard.call(() -> "ok");
    for (int i = 0; i < 2; i++) {
      assertThatThrownBy(() -> guard.call(DependencyGuardTest::fail))
          .isInstanceOf(RuntimeException.class);
    }
    assertThat(guard.isOpen()).as("dos y dos no son tres seguidos").isFalse();
  }

  @Test
  void aProbeAfterTheWaitClosesTheCircuitIfItSucceeds() {
    DependencyGuard guard = guard(2, 1);
    assertThatThrownBy(() -> guard.call(DependencyGuardTest::fail))
        .isInstanceOf(RuntimeException.class);
    assertThat(guard.isOpen()).isTrue();

    nanos.addAndGet(10 * SECOND - 1);
    assertThatThrownBy(() -> guard.call(() -> "x")).as("un ns antes").isInstanceOf(Rejected.class);

    nanos.addAndGet(1);
    assertThat(guard.call(() -> "prueba")).isEqualTo("prueba");
    assertThat(guard.isOpen()).isFalse();
    assertThat(circuitChanges).containsExactly(true, false);
  }

  @Test
  void aFailedProbeReopensForAnotherFullWait() {
    DependencyGuard guard = guard(2, 1);
    assertThatThrownBy(() -> guard.call(DependencyGuardTest::fail))
        .isInstanceOf(RuntimeException.class);
    nanos.addAndGet(10 * SECOND);

    assertThatThrownBy(() -> guard.call(DependencyGuardTest::fail))
        .isInstanceOf(IllegalStateException.class);

    assertThat(guard.isOpen()).isTrue();
    assertThatThrownBy(() -> guard.call(() -> "x")).isInstanceOf(Rejected.class);
    nanos.addAndGet(10 * SECOND);
    assertThat(guard.call(() -> "ok")).isEqualTo("ok");
  }

  @Test
  void aResultMarkedAsFailureCountsWithoutThrowing() {
    DependencyGuard guard = guard(2, 2);
    for (int i = 0; i < 2; i++) {
      assertThat(guard.call(() -> "transitorio", "transitorio"::equals)).isEqualTo("transitorio");
    }
    assertThat(guard.isOpen()).isTrue();
  }

  @Test
  void exposesItsNameAndOnlyOneProbeTravelsWhileTheCircuitRecovers() throws Exception {
    DependencyGuard guard = guard(2, 1);
    assertThat(guard.name()).isEqualTo("dep");
    assertThatThrownBy(() -> guard.call(DependencyGuardTest::fail))
        .isInstanceOf(RuntimeException.class);
    nanos.addAndGet(10 * SECOND);

    CountDownLatch inside = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    ExecutorService pool = Executors.newSingleThreadExecutor();
    try {
      Future<String> probe =
          pool.submit(
              () ->
                  guard.call(
                      () -> {
                        inside.countDown();
                        await(release);
                        return "prueba";
                      }));
      assertThat(inside.await(5, TimeUnit.SECONDS)).isTrue();

      assertThatThrownBy(() -> guard.call(() -> "segunda"))
          .as("mientras la prueba viaja, nadie más pasa")
          .isInstanceOfSatisfying(
              Rejected.class, r -> assertThat(r.reason()).isEqualTo(Reason.CIRCUIT_OPEN));

      release.countDown();
      assertThat(probe.get(5, TimeUnit.SECONDS)).isEqualTo("prueba");
    } finally {
      pool.shutdownNow();
    }
    assertThat(guard.isOpen()).isFalse();
    assertThat(guard.call(() -> "normal")).isEqualTo("normal");
  }

  @Test
  void aFailedProbeDoesNotNotifyTheCircuitAsNewlyOpened() {
    DependencyGuard guard = guard(2, 1);
    assertThatThrownBy(() -> guard.call(DependencyGuardTest::fail))
        .isInstanceOf(RuntimeException.class);
    nanos.addAndGet(10 * SECOND);

    assertThatThrownBy(() -> guard.call(DependencyGuardTest::fail))
        .isInstanceOf(IllegalStateException.class);

    assertThat(circuitChanges).as("sigue abierto: no hay un cambio nuevo").containsExactly(true);
    assertThat(guard.inFlight()).isZero();
  }

  @Test
  void rejectsInvalidSettings() {
    Duration oneSecond = Duration.ofSeconds(1);
    assertThatThrownBy(() -> new Settings(0, 1, oneSecond))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new Settings(1, 0, oneSecond))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new Settings(1, 1, Duration.ZERO))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private static void await(CountDownLatch latch) {
    try {
      latch.await(5, TimeUnit.SECONDS);
    } catch (InterruptedException _) {
      Thread.currentThread().interrupt();
    }
  }
}
