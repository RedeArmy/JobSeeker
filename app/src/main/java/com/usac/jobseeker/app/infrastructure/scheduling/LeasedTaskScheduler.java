package com.usac.jobseeker.app.infrastructure.scheduling;

import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.Trigger;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.support.ScheduledMethodRunnable;

/**
 * Planificador que arrienda cada `@Scheduled` antes de cada pasada (TD-072): con dos instancias,
 * solo una ejecuta el trabajo. Se hace aquí y no en cada trabajo para no tocar diez clases de seis
 * módulos ni olvidar el siguiente que se añada: lo seguro es lo predeterminado, y lo que se salta
 * se nombra en la configuración.
 *
 * <p>Si no se pudo tomar el arrendamiento por un fallo de la base, la pasada se omite: sin base el
 * trabajo no habría podido hacer nada, y la siguiente lo reintenta.
 */
public class LeasedTaskScheduler extends ThreadPoolTaskScheduler {

  private static final long serialVersionUID = 1L;
  private static final Logger LOG = LoggerFactory.getLogger(LeasedTaskScheduler.class);

  private final transient JdbcScheduledJobLeases leases;
  private final transient SchedulingProperties properties;
  private final transient MeterRegistry meters;
  private final Set<String> unguarded;

  public LeasedTaskScheduler(
      JdbcScheduledJobLeases leases, SchedulingProperties properties, MeterRegistry meters) {
    this.leases = leases;
    this.properties = properties;
    this.meters = meters;
    this.unguarded = Set.copyOf(properties.unguarded());
  }

  /** `Clase.método` de una tarea `@Scheduled`; vacío si la tarea no viene de esa anotación. */
  static String jobName(Runnable task) {
    if (task instanceof ScheduledMethodRunnable method) {
      String type = method.getTarget().getClass().getSimpleName();
      return type + "." + method.getMethod().getName();
    }
    return null;
  }

  // Arrienda, ejecuta y libera; un trabajo ajeno a `@Scheduled` o marcado como seguro corre
  // directo.
  Runnable leased(Runnable task) {
    String job = jobName(task);
    if (job == null || unguarded.contains(job)) {
      return task;
    }
    return () -> {
      String owner = UUID.randomUUID().toString();
      Duration lease = properties.lease();
      if (!acquire(job, owner, lease)) {
        meters.counter("jobseeker_scheduled_job_skipped_total", "job", job).increment();
        LOG.debug("event=scheduled_job_skipped job={} Otra instancia tiene el arrendamiento", job);
        return;
      }
      try {
        task.run();
      } finally {
        release(job, owner);
      }
    };
  }

  @SuppressWarnings("PMD.AvoidCatchingGenericException") // un fallo de la base omite la pasada
  private boolean acquire(String job, String owner, Duration lease) {
    try {
      return leases.tryAcquire(job, owner, lease);
    } catch (RuntimeException failure) {
      LOG.error(
          "event=scheduled_job_lease_failed job={} No se pudo arrendar el trabajo", job, failure);
      return false;
    }
  }

  @SuppressWarnings("PMD.AvoidCatchingGenericException") // el arrendamiento vence solo si falla
  private void release(String job, String owner) {
    try {
      leases.release(job, owner);
    } catch (RuntimeException failure) {
      LOG.warn(
          "event=scheduled_job_release_failed job={} Quedará arrendado hasta que venza",
          job,
          failure);
    }
  }

  @Override
  public java.util.concurrent.ScheduledFuture<?> schedule(Runnable task, Trigger trigger) {
    return super.schedule(leased(task), trigger);
  }

  @Override
  public java.util.concurrent.ScheduledFuture<?> schedule(Runnable task, Instant startTime) {
    return super.schedule(leased(task), startTime);
  }

  @Override
  public java.util.concurrent.ScheduledFuture<?> scheduleAtFixedRate(
      Runnable task, Instant startTime, Duration period) {
    return super.scheduleAtFixedRate(leased(task), startTime, period);
  }

  @Override
  public java.util.concurrent.ScheduledFuture<?> scheduleAtFixedRate(
      Runnable task, Duration period) {
    return super.scheduleAtFixedRate(leased(task), period);
  }

  @Override
  public java.util.concurrent.ScheduledFuture<?> scheduleWithFixedDelay(
      Runnable task, Instant startTime, Duration delay) {
    return super.scheduleWithFixedDelay(leased(task), startTime, delay);
  }

  @Override
  public java.util.concurrent.ScheduledFuture<?> scheduleWithFixedDelay(
      Runnable task, Duration delay) {
    return super.scheduleWithFixedDelay(leased(task), delay);
  }
}
