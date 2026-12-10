package com.usac.jobseeker.app.infrastructure.features;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param cacheTtl cuánto se reutiliza la lectura de las banderas antes de volver a la base: es lo
 *     que tarda otra instancia en ver un cambio (ADR-0033, decisión 4)
 * @param failureBackoff cuánto se espera tras un fallo de la base antes de volver a intentar la
 *     lectura (TD-075); durante ese tiempo se sirve el último estado conocido
 */
@ConfigurationProperties("jobseeker.features")
public record FeatureFlagProperties(
    @DefaultValue("5s") Duration cacheTtl, @DefaultValue("5s") Duration failureBackoff) {

  public FeatureFlagProperties {
    if (cacheTtl.isNegative()) {
      throw new IllegalArgumentException("cache-ttl no puede ser negativo");
    }
    if (failureBackoff.isNegative()) {
      throw new IllegalArgumentException("failure-backoff no puede ser negativo");
    }
  }
}
