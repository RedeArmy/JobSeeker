package com.usac.jobseeker.common.application.resilience;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Protege a quien llama de una dependencia lenta o caída (TD-074): un mamparo (*bulkhead*) que
 * limita las llamadas simultáneas y un cortacircuitos (*circuit breaker*) que, tras varios fallos
 * seguidos, rechaza de inmediato durante un tiempo. Sin esto, un antivirus o un servicio de
 * identidad lentos (sin llegar a caídos) mantienen cada hilo de petición hasta su tiempo de espera
 * y acaban con los 200 hilos de Tomcat, dejando sin servicio también las rutas que no los usan.
 *
 * <p>Rechazar es barato y no espera: la persona recibe un 503 al instante en vez de una espera de
 * decenas de segundos. Quien llama decide cómo traducir {@link Rejected} (en el antivirus, a «no
 * disponible», que nunca es «limpio»). Solo usa el JDK: `common` no depende de ningún marco.
 */
public final class DependencyGuard {

  /** Por qué no se intentó la llamada. */
  public enum Reason {
    /** Ya hay el máximo de llamadas en curso. */
    BULKHEAD_FULL,
    /** Hubo demasiados fallos seguidos y el circuito está abierto. */
    CIRCUIT_OPEN
  }

  /** La llamada no se intentó: el mamparo está lleno o el circuito abierto. */
  public static final class Rejected extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final Reason rejectionReason;

    Rejected(String dependency, Reason reason) {
      super("Llamada rechazada a " + dependency + ": " + reason);
      this.rejectionReason = reason;
    }

    public Reason reason() {
      return rejectionReason;
    }
  }

  /** Observador de lo que ocurre, para medirlo sin que `common` conozca Micrometer. */
  public interface Listener {

    Listener NONE = new Listener() {};

    default void rejected(Reason reason) {}

    default void circuitChanged(boolean open) {}
  }

  /**
   * @param maxConcurrent llamadas simultáneas como máximo
   * @param failureThreshold fallos seguidos que abren el circuito
   * @param openFor cuánto rechaza el circuito antes de dejar pasar una llamada de prueba
   */
  public record Settings(int maxConcurrent, int failureThreshold, Duration openFor) {

    public Settings {
      if (maxConcurrent < 1 || failureThreshold < 1) {
        throw new IllegalArgumentException(
            "max-concurrent y failure-threshold deben ser positivos");
      }
      Objects.requireNonNull(openFor, "openFor");
      if (openFor.isNegative() || openFor.isZero()) {
        throw new IllegalArgumentException("open-for debe ser positivo");
      }
    }
  }

  private final String dependencyName;
  private final Settings settings;
  private final LongSupplier nanoClock;
  private final Listener listener;
  private final Semaphore slots;
  private final AtomicInteger activeCalls = new AtomicInteger();

  // Estado del circuito, siempre bajo `lock`: las transiciones son raras y cortas.
  private final Object lock = new Object();
  private int consecutiveFailures;
  private boolean open;
  private long reopenAt;
  private boolean probeInFlight;

  public DependencyGuard(
      String name, Settings settings, LongSupplier nanoClock, Listener listener) {
    this.dependencyName = Objects.requireNonNull(name, "name");
    this.settings = Objects.requireNonNull(settings, "settings");
    this.nanoClock = Objects.requireNonNull(nanoClock, "nanoClock");
    this.listener = Objects.requireNonNull(listener, "listener");
    this.slots = new Semaphore(settings.maxConcurrent());
  }

  /**
   * Ejecuta la llamada si el mamparo y el circuito lo permiten. Cualquier excepción de la acción
   * cuenta como fallo y se relanza; usar {@link #call(Supplier, Predicate)} cuando el fallo se
   * expresa en el resultado y no en una excepción.
   *
   * @throws Rejected si no se intentó la llamada
   */
  public <T> T call(Supplier<T> action) {
    return call(action, result -> false);
  }

  /**
   * Como {@link #call(Supplier)}, pero un resultado que `isFailure` marque también cuenta como
   * fallo (por ejemplo, un resultado «transitorio» que no lanza).
   */
  @SuppressWarnings("PMD.AvoidCatchingGenericException") // se registra el fallo y se relanza igual
  public <T> T call(Supplier<T> action, Predicate<T> isFailure) {
    boolean probe = admitThroughCircuit();
    if (!slots.tryAcquire()) {
      releaseProbe(probe);
      reject(Reason.BULKHEAD_FULL);
    }
    activeCalls.incrementAndGet();
    boolean failed = true;
    try {
      T result = action.get();
      failed = isFailure.test(result);
      return result;
    } finally {
      activeCalls.decrementAndGet();
      slots.release();
      recordOutcome(!failed, probe);
    }
  }

  /** Llamadas en curso ahora mismo (para un indicador). */
  public int inFlight() {
    return activeCalls.get();
  }

  /** Si el circuito está abierto ahora mismo (para un indicador). */
  public boolean isOpen() {
    synchronized (lock) {
      return open;
    }
  }

  public String name() {
    return dependencyName;
  }

  // Devuelve si esta llamada es la de prueba de un circuito que ya cumplió su espera.
  private boolean admitThroughCircuit() {
    synchronized (lock) {
      if (!open) {
        return false;
      }
      if (nanoClock.getAsLong() - reopenAt >= 0 && !probeInFlight) {
        probeInFlight = true;
        return true;
      }
    }
    reject(Reason.CIRCUIT_OPEN);
    return false;
  }

  private void releaseProbe(boolean probe) {
    if (probe) {
      synchronized (lock) {
        probeInFlight = false;
      }
    }
  }

  private void recordOutcome(boolean success, boolean probe) {
    boolean changed = false;
    boolean nowOpen;
    synchronized (lock) {
      if (probe) {
        probeInFlight = false;
      }
      if (success) {
        consecutiveFailures = 0;
        changed = open;
        open = false;
      } else {
        consecutiveFailures++;
        if (probe || (!open && consecutiveFailures >= settings.failureThreshold())) {
          changed = !open;
          open = true;
          reopenAt = nanoClock.getAsLong() + settings.openFor().toNanos();
        }
      }
      nowOpen = open;
    }
    if (changed) {
      listener.circuitChanged(nowOpen);
    }
  }

  private void reject(Reason reason) {
    listener.rejected(reason);
    throw new Rejected(dependencyName, reason);
  }
}
