package com.usac.jobseeker.app.infrastructure.features;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param cacheTtl cuánto se reutiliza la lectura de las banderas antes de volver a la base: es lo
 *     que tarda otra instancia en ver un cambio (ADR-0033, decisión 4)
 */
@ConfigurationProperties("jobseeker.features")
public record FeatureFlagProperties(@DefaultValue("5s") Duration cacheTtl) {

  public FeatureFlagProperties {
    if (cacheTtl.isNegative()) {
      throw new IllegalArgumentException("cache-ttl no puede ser negativo");
    }
  }
}
