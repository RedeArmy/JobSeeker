package com.usac.jobseeker.app.infrastructure.resilience;

import com.usac.jobseeker.common.application.resilience.DependencyGuard.Settings;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Límites de simultaneidad y cortacircuitos por dependencia (TD-074). Los valores viven en
 * configuración y no en el código: se calibran con tráfico real, como los del límite de tasa.
 *
 * @param malwareScan el antivirus: cada subida mantiene su hilo hasta que `clamd` responde
 * @param identityRefresh la renovación del refresh token en Clavaris, por la prueba de vida
 */
@ConfigurationProperties("jobseeker.resilience")
public record ResilienceProperties(
    @DefaultValue Guard malwareScan, @DefaultValue Guard identityRefresh) {

  /**
   * @param maxConcurrent llamadas simultáneas como máximo; la siguiente recibe un rechazo inmediato
   * @param failureThreshold fallos seguidos que abren el circuito
   * @param openFor cuánto rechaza el circuito antes de dejar pasar una llamada de prueba
   */
  public record Guard(
      @DefaultValue("8") int maxConcurrent,
      @DefaultValue("5") int failureThreshold,
      @DefaultValue("15s") Duration openFor) {

    public Settings settings() {
      return new Settings(maxConcurrent, failureThreshold, openFor);
    }
  }
}
