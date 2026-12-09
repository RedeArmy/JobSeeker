package com.usac.jobseeker.app.infrastructure.ratelimit;

import com.usac.jobseeker.app.infrastructure.ratelimit.RateLimitProperties.Policy;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Respaldo en memoria del límite de tasa (TD-068): mientras Redis no responde, las políticas que
 * cuestan dinero o CPU (inicio de sesión, subidas, búsqueda, exportación) siguen limitadas por
 * instancia en vez de quedar abiertas, que es lo que una caída accidental o provocada abriría.
 *
 * <p>La memoria está acotada: un cubo por clave (IP o cuenta) en un mapa LRU de tamaño fijo, así un
 * atacante con muchas direcciones no la agota. A cambio, al desalojar un cubo se pierde su cuenta;
 * es un límite aproximado y por instancia, no el exacto y compartido de Redis.
 */
final class LocalFallbackLimiter {

  /** Cubos vivos como máximo: unas decenas de bytes cada uno, del orden de un megabyte. */
  static final int MAX_BUCKETS = 20_000;

  private final Map<String, Bucket> buckets =
      new LinkedHashMap<>(1024, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Bucket> eldest) {
          return size() > MAX_BUCKETS;
        }
      };

  /** Consume una ficha del cubo local de `key` bajo `policyName`. */
  RateLimitDecision tryConsume(String policyName, Policy policy, String key) {
    ConsumptionProbe probe = bucket(policyName + ":" + key, policy).tryConsumeAndReturnRemaining(1);
    return new RateLimitDecision(
        probe.isConsumed(),
        policy.capacity(),
        probe.getRemainingTokens(),
        probe.isConsumed() ? 0 : retryAfter(probe));
  }

  // El mapa LRU no es seguro entre hilos: la sección es mínima y solo se usa durante una caída.
  private synchronized Bucket bucket(String id, Policy policy) {
    return buckets.computeIfAbsent(
        id,
        k ->
            Bucket.builder()
                .addLimit(
                    Bandwidth.builder()
                        .capacity(policy.capacity())
                        .refillGreedy(policy.refillTokens(), policy.refillPeriod())
                        .build())
                .build());
  }

  /** Segundos hacia arriba: un `Retry-After: 0` invitaría a reintentar de inmediato y fallar. */
  private static long retryAfter(ConsumptionProbe probe) {
    return Math.max(
        1, Duration.ofNanos(probe.getNanosToWaitForRefill()).plusMillis(999).toSeconds());
  }

  synchronized int bucketCount() {
    return buckets.size();
  }
}
