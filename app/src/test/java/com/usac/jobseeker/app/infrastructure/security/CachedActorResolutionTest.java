package com.usac.jobseeker.app.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.application.usecase.resolveactor.ActorResolution;
import com.usac.jobseeker.auth.application.usecase.resolveactor.ResolveActorQuery;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.Actor;
import com.usac.jobseeker.common.domain.model.Capability;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/**
 * TD-073: la cuenta resuelta se recuerda unos segundos entre peticiones, y se olvida al cambiar, al
 * vencer el plazo o si se rechaza. Reloj controlado: ninguna prueba espera de verdad.
 */
class CachedActorResolutionTest {

  private static final long SECOND = Duration.ofSeconds(1).toNanos();

  private final AccountId account = new AccountId(UUID.randomUUID());
  private final AtomicLong nanos = new AtomicLong(1_000L * SECOND);
  private final List<AccountId> asked = new ArrayList<>();
  private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
  private ActorResolution answer =
      new ActorResolution.Resolved(new Actor(account, Set.of(Capability.CANDIDATE)));

  private ActorCache cache(Duration ttl, int maxSize) {
    return new ActorCache(new ActorCacheProperties(ttl, maxSize), nanos::get);
  }

  private CachedActorResolution resolution(ActorCache cache) {
    return new CachedActorResolution(
        query -> {
          asked.add(query.accountId());
          return answer;
        },
        cache,
        meters);
  }

  private ResolveActorQuery query() {
    return new ResolveActorQuery(account);
  }

  @Test
  void aResolvedAccountIsRememberedBetweenRequestsUntilTheTtlPasses() {
    var resolution = resolution(cache(Duration.ofSeconds(5), 100));

    resolution.execute(query());
    nanos.addAndGet(5 * SECOND - 1);
    resolution.execute(query());
    assertThat(asked).as("dentro del plazo no vuelve a la base").hasSize(1);

    nanos.addAndGet(1);
    resolution.execute(query());
    assertThat(asked).as("vencido el plazo, pregunta de nuevo").hasSize(2);
    assertThat(meters.counter("jobseeker_actor_cache_total", "result", "hit").count()).isOne();
    assertThat(meters.counter("jobseeker_actor_cache_total", "result", "miss").count())
        .isEqualTo(2);
  }

  // El cambio hecho por esta instancia se ve al instante, no tras el plazo.
  @Test
  void aChangeNotifiedByTheWriterIsSeenImmediately() {
    ActorCache cache = cache(Duration.ofSeconds(5), 100);
    var resolution = resolution(cache);
    resolution.execute(query());

    answer = new ActorResolution.Resolved(new Actor(account, Set.of(Capability.RECRUITER)));
    cache.forget(account);
    ActorResolution after = resolution.execute(query());

    assertThat(asked).hasSize(2);
    assertThat(((ActorResolution.Resolved) after).actor().capabilities())
        .containsExactly(Capability.RECRUITER);
  }

  // Un rechazo nunca se recuerda: un «no» se comprueba siempre, y uno nuevo borra el «sí» viejo.
  @Test
  void aRejectionIsNeverCachedAndEvictsThePreviousYes() {
    ActorCache cache = cache(Duration.ofSeconds(60), 100);
    var resolution = resolution(cache);
    resolution.execute(query());
    nanos.addAndGet(61 * SECOND);

    answer = new ActorResolution.Rejected(ActorResolution.Reason.PENDING_DELETION);
    resolution.execute(query());
    resolution.execute(query());

    assertThat(asked).as("el rechazo se pregunta cada vez").hasSize(3);
    assertThat(cache.size()).isZero();
  }

  @Test
  void aTtlOfZeroTurnsItOffAndEveryCallGoesToTheDatabase() {
    var resolution = resolution(cache(Duration.ZERO, 100));

    resolution.execute(query());
    resolution.execute(query());

    assertThat(asked).hasSize(2);
  }

  @Test
  void memoryIsBoundedByDroppingEverythingPastTheLimit() {
    ActorCache cache = cache(Duration.ofSeconds(60), 3);
    var resolution = resolution(cache);
    for (int i = 0; i < 4; i++) {
      AccountId other = new AccountId(UUID.randomUUID());
      answer = new ActorResolution.Resolved(new Actor(other, Set.of(Capability.CANDIDATE)));
      resolution.execute(new ResolveActorQuery(other));
    }

    assertThat(cache.size()).isLessThanOrEqualTo(3);
  }
}
