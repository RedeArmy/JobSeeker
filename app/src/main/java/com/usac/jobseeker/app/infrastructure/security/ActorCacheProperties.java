package com.usac.jobseeker.app.infrastructure.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Memoria entre peticiones de la resolución de actor (TD-073, ADR-0020 enmienda). Resolver al actor
 * cuesta una transacción a la base en cada petición autenticada; con el pooler de Supabase en modo
 * transacción eso compite con el resto por unas pocas conexiones.
 *
 * @param ttl cuánto se recuerda una cuenta resuelta; es la obsolescencia máxima de un cambio hecho
 *     por OTRA instancia (los cambios de esta instancia invalidan al instante). `0` la apaga
 * @param maxSize cuentas recordadas como máximo; pasado el tope se vacía la memoria
 */
@ConfigurationProperties("jobseeker.auth.actor-cache")
public record ActorCacheProperties(
    @DefaultValue("5s") Duration ttl, @DefaultValue("10000") int maxSize) {

  public ActorCacheProperties {
    if (ttl.isNegative()) {
      throw new IllegalArgumentException("ttl no puede ser negativo");
    }
    if (maxSize <= 0) {
      throw new IllegalArgumentException("max-size debe ser positivo");
    }
  }

  public boolean enabled() {
    return !ttl.isZero();
  }
}
