package com.usac.jobseeker.app.infrastructure.features;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;

/**
 * `jobseeker_feature_flag_state{flag}`: 0 apagada, 1 piloto, 2 encendida, para ver en Grafana qué
 * está encendido en cada entorno (ADR-0033). Lee la caché, no la base.
 */
class FeatureFlagMetrics implements MeterBinder {

  private final CachedFeatureFlags flags;

  FeatureFlagMetrics(CachedFeatureFlags flags) {
    this.flags = flags;
  }

  @Override
  public void bindTo(MeterRegistry registry) {
    for (String name : FeatureFlags.CATALOG.keySet()) {
      Gauge.builder("jobseeker.feature.flag.state", flags, f -> f.stateOf(name).ordinal())
          .description("Estado de la bandera: 0 OFF, 1 PILOT, 2 ON")
          .tag("flag", name)
          .register(registry);
    }
  }
}
