package com.usac.jobseeker.app.infrastructure.security;

import com.usac.jobseeker.auth.application.usecase.resolveactor.ActorResolution;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ResolveActorQuery;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ResolveActorUseCase;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Objects;
import java.util.Optional;

/**
 * Recuerda unos segundos la cuenta ya resuelta, entre peticiones (TD-073): ahorra la transacción de
 * lectura que cada petición autenticada pagaba para saber qué capacidades tiene la cuenta.
 *
 * <p>Qué la hace segura, y qué no:
 *
 * <ul>
 *   <li>Solo se recuerda una cuenta resuelta, nunca un rechazo (misma regla que {@link
 *       RequestScopedActorResolution}, por la carrera del primer acceso): un «no» se vuelve a
 *       comprobar siempre.
 *   <li>Todo cambio hecho por esta instancia la invalida al instante ({@link ActorCache#forget},
 *       avisado por el adaptador que escribe, sin que cada caso de uso lo recuerde).
 *   <li>Lo que otra instancia cambie se ve, como mucho, tras `ttl`: es la obsolescencia máxima
 *       aceptada y está escrita en la enmienda de ADR-0020. El aviso llega aunque la transacción se
 *       revierta, y una lectura concurrente puede volver a recordar el estado anterior al commit:
 *       el plazo también acota esa carrera.
 * </ul>
 */
public class CachedActorResolution implements ResolveActorUseCase {

  private final ResolveActorUseCase delegate;
  private final ActorCache cache;
  private final MeterRegistry meters;

  public CachedActorResolution(
      ResolveActorUseCase delegate, ActorCache cache, MeterRegistry meters) {
    this.delegate = Objects.requireNonNull(delegate, "delegate");
    this.cache = Objects.requireNonNull(cache, "cache");
    this.meters = Objects.requireNonNull(meters, "meters");
  }

  @Override
  public ActorResolution execute(ResolveActorQuery query) {
    if (!cache.enabled()) {
      return delegate.execute(query);
    }
    Optional<ActorResolution.Resolved> known = cache.get(query.accountId());
    if (known.isPresent()) {
      count("hit");
      return known.get();
    }
    count("miss");
    ActorResolution fresh = delegate.execute(query);
    if (fresh instanceof ActorResolution.Resolved resolved) {
      cache.put(query.accountId(), resolved);
    } else {
      cache.forget(query.accountId());
    }
    return fresh;
  }

  private void count(String result) {
    meters.counter("jobseeker_actor_cache_total", "result", result).increment();
  }
}
