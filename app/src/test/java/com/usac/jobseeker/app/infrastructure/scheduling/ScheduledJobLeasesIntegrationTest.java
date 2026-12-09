package com.usac.jobseeker.app.infrastructure.scheduling;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.app.infrastructure.security.ManualOutboxIntegrationTest;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.support.ScheduledMethodRunnable;

/**
 * TD-072 contra Postgres real: dos «instancias» (dos planificadores con su propio arrendamiento
 * sobre la misma base) y un trabajo `@Scheduled` verdadero. No arranca dos contextos de Spring
 * (TD-017): lo que importa es el arrendamiento en la base, que es lo que comparten las instancias.
 */
class ScheduledJobLeasesIntegrationTest extends ManualOutboxIntegrationTest {

  @Autowired private JdbcClient jdbc;
  @Autowired private JdbcTemplate template;

  /** Un trabajo con `@Scheduled`-style: lo único que el planificador necesita es el método. */
  public static class SampleJob {
    final AtomicInteger runs = new AtomicInteger();
    final CountDownLatch inside = new CountDownLatch(1);
    final CountDownLatch release = new CountDownLatch(1);
    volatile boolean block;

    public void run() throws InterruptedException {
      runs.incrementAndGet();
      if (block) {
        inside.countDown();
        release.await(10, TimeUnit.SECONDS);
      }
    }
  }

  public static class FailingJob {
    public void run() {
      throw new IllegalStateException("fallo");
    }
  }

  private LeasedTaskScheduler instance(Duration lease, List<String> unguarded) {
    return new LeasedTaskScheduler(
        new JdbcScheduledJobLeases(jdbc),
        new SchedulingProperties(lease, unguarded),
        new SimpleMeterRegistry());
  }

  private static Runnable scheduled(SampleJob job) throws NoSuchMethodException {
    return new ScheduledMethodRunnable(job, SampleJob.class.getMethod("run"));
  }

  @Test
  void whileOneInstanceRunsAJobTheOtherSkipsIt() throws Exception {
    template.update("delete from scheduled_job_leases");
    var one = instance(Duration.ofMinutes(5), List.of());
    var two = instance(Duration.ofMinutes(5), List.of());
    var job = new SampleJob();
    job.block = true;
    ExecutorService pool = Executors.newSingleThreadExecutor();
    try {
      Future<?> running = pool.submit(() -> one.leased(asRunnable(job)).run());
      assertThat(job.inside.await(10, TimeUnit.SECONDS)).isTrue();

      two.leased(asRunnable(job)).run();
      assertThat(job.runs).as("la segunda instancia no ejecutó").hasValue(1);

      job.release.countDown();
      running.get(10, TimeUnit.SECONDS);
    } finally {
      pool.shutdownNow();
    }

    // Terminada la pasada, el arrendamiento se libera y cualquiera puede tomar la siguiente.
    job.block = false;
    two.leased(asRunnable(job)).run();
    assertThat(job.runs).hasValue(2);
  }

  @Test
  void anExpiredLeaseIsTakenOverByAnotherInstance() {
    var leases = new JdbcScheduledJobLeases(jdbc);
    assertThat(leases.tryAcquire("trabajo-vencido", "a", Duration.ofSeconds(1))).isTrue();
    assertThat(leases.tryAcquire("trabajo-vencido", "b", Duration.ofMinutes(1))).isFalse();

    org.awaitility.Awaitility.await()
        .atMost(Duration.ofSeconds(10))
        .pollInterval(Duration.ofMillis(200))
        .until(() -> leases.tryAcquire("trabajo-vencido", "b", Duration.ofMinutes(1)));

    // Quien perdió el arrendamiento no puede liberar el del nuevo dueño.
    leases.release("trabajo-vencido", "a");
    assertThat(leases.tryAcquire("trabajo-vencido", "c", Duration.ofMinutes(1))).isFalse();
  }

  @Test
  void aFailingJobStillReleasesItsLease() throws Exception {
    template.update("delete from scheduled_job_leases");
    var one = instance(Duration.ofMinutes(5), List.of());
    var failing = new ScheduledMethodRunnable(new FailingJob(), FailingJob.class.getMethod("run"));
    try {
      one.leased(failing).run();
    } catch (IllegalStateException expected) {
      assertThat(expected).hasMessage("fallo");
    }

    assertThat(
            new JdbcScheduledJobLeases(jdbc)
                .tryAcquire(LeasedTaskScheduler.jobName(failing), "otra", Duration.ofMinutes(1)))
        .isTrue();
  }

  @Test
  void anUnguardedJobAndPlainRunnablesRunWithoutALease() throws Exception {
    template.update("delete from scheduled_job_leases");
    var job = new SampleJob();
    var scheduler = instance(Duration.ofMinutes(5), List.of("SampleJob.run"));

    scheduler.leased(asRunnable(job)).run();
    scheduler.leased(asRunnable(job)).run();
    Runnable plain = job.runs::incrementAndGet;
    assertThat(scheduler.leased(plain)).isSameAs(plain);

    assertThat(job.runs).hasValue(2);
    assertThat(template.queryForObject("select count(*) from scheduled_job_leases", Integer.class))
        .as("sin filas de arrendamiento")
        .isZero();
  }

  private static Runnable asRunnable(SampleJob job) {
    try {
      return scheduled(job);
    } catch (NoSuchMethodException e) {
      throw new IllegalStateException(e);
    }
  }
}
