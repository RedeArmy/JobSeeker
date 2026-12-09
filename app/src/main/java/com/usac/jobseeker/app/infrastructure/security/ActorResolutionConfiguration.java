package com.usac.jobseeker.app.infrastructure.security;

import com.usac.jobseeker.auth.application.usecase.resolveactor.ResolveActorUseCase;
import com.usac.jobseeker.common.application.account.AccountChangeObserver;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * Registra la resolución de actor con memoria por petición como la preferida (y el aviso que la
 * invalida): el `ActorFilter` y los adaptadores de los módulos de negocio piden
 * `ResolveActorUseCase` por tipo y reciben esta, de modo que comparten la primera consulta. La
 * original sigue disponible por su nombre.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ActorCacheProperties.class)
class ActorResolutionConfiguration {

  /**
   * Las escrituras de `accounts` avisan aquí (aprovisionar, estado de la identidad, capacidades,
   * borrado): se olvida esa cuenta en la memoria de la petición y en la de entre peticiones.
   */
  @Bean
  AccountChangeObserver actorResolutionInvalidation(ActorCache cache) {
    return accountId -> {
      ActorResolutionScope.forget(accountId);
      cache.forget(accountId);
    };
  }

  // TD-073: memoria de unos segundos entre peticiones, debajo de la de cada petición. El almacén va
  // aparte del caso de uso para que el aviso de cambio no cree un ciclo con quien escribe.
  @Bean
  ActorCache actorCache(ActorCacheProperties properties) {
    return new ActorCache(properties, System::nanoTime);
  }

  @Bean
  @Primary
  ResolveActorUseCase requestScopedResolveActor(
      @Qualifier("resolveActorUseCase") ResolveActorUseCase original,
      ActorCache cache,
      MeterRegistry meters) {
    return new RequestScopedActorResolution(new CachedActorResolution(original, cache, meters));
  }
}
