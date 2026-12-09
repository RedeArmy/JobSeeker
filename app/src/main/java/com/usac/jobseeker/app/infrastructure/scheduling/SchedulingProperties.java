package com.usac.jobseeker.app.infrastructure.scheduling;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Arrendamiento de los trabajos programados (TD-072).
 *
 * @param lease cuánto se reserva un trabajo al empezar una pasada. Debe superar lo que tarda la
 *     pasada más larga: si una instancia muere a medias, el trabajo no vuelve a correr en ninguna
 *     hasta que venza. Una pasada que exceda el plazo podría solaparse con la siguiente.
 * @param unguarded trabajos que no se arriendan por ser seguros entre instancias (reclaman con `FOR
 *     UPDATE SKIP LOCKED`) y correr cada pocos segundos; se nombran `Clase.método`
 */
@ConfigurationProperties("jobseeker.scheduling")
public record SchedulingProperties(
    @DefaultValue("30m") Duration lease, @DefaultValue List<String> unguarded) {

  public SchedulingProperties {
    if (lease.isZero() || lease.isNegative()) {
      throw new IllegalArgumentException("jobseeker.scheduling.lease debe ser positivo");
    }
    unguarded = List.copyOf(unguarded);
  }
}
