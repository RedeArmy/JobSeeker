package com.usac.jobseeker.job.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuración de `job` (`jobseeker.job.*`): nada de esto va fijo en código, porque se calibra con
 * el uso real.
 *
 * @param publishing los topes de vacantes publicadas a la vez según la confianza (REQ-R-10)
 */
@ConfigurationProperties("jobseeker.job")
public record JobProperties(
    @DefaultValue Publishing publishing,
    @DefaultValue Questions questions,
    @DefaultValue Lifecycle lifecycle,
    @DefaultValue Scheduling scheduling) {

  /**
   * @param unverifiedMaxPublished vacantes que puede tener publicadas una cuenta sin verificar: lo
   *     bastante para probar el producto, y poco para un señuelo (amenaza T-N1)
   * @param verifiedMaxPublished el tope de una cuenta verificada; nunca menor que el anterior
   */
  public record Publishing(
      @DefaultValue("2") int unverifiedMaxPublished,
      @DefaultValue("100") int verifiedMaxPublished) {}

  /**
   * @param archivalDelayDays días que una vacante cerrada espera antes de archivarse (BR-JOB-06):
   *     de 3 a 5, 4 por omisión; cambiarlo es un despliegue y no una tabla (decisión D5 del TDD)
   * @param archivalBatchSize vacantes que archiva una pasada: acota la transacción
   */
  public record Lifecycle(
      @DefaultValue("4") int archivalDelayDays, @DefaultValue("200") int archivalBatchSize) {

    public static final int MIN_DELAY_DAYS = 3;
    public static final int MAX_DELAY_DAYS = 5;

    public Lifecycle {
      if (archivalDelayDays < MIN_DELAY_DAYS || archivalDelayDays > MAX_DELAY_DAYS) {
        throw new IllegalArgumentException(
            "jobseeker.job.lifecycle.archival-delay-days debe estar entre "
                + MIN_DELAY_DAYS
                + " y "
                + MAX_DELAY_DAYS);
      }
      if (archivalBatchSize <= 0) {
        throw new IllegalArgumentException(
            "jobseeker.job.lifecycle.archival-batch-size debe ser positivo");
      }
    }
  }

  /**
   * @param horizonDays hasta cuántos días hacia adelante se acepta una fecha (BR-JOB-29)
   * @param maxLatenessHours cuánto después de su fecha una programación aún se ejecuta; pasado eso
   *     se omite (BR-JOB-29)
   * @param batchSize programaciones que resuelve una pasada: acota la transacción
   * @param zone zona en que la pantalla interpreta la hora que escribe el reclutador; se guarda
   *     siempre en UTC
   */
  public record Scheduling(
      @DefaultValue("365") int horizonDays,
      @DefaultValue("24") int maxLatenessHours,
      @DefaultValue("100") int batchSize,
      @DefaultValue("America/Guatemala") String zone) {

    public Scheduling {
      if (horizonDays <= 0 || maxLatenessHours <= 0 || batchSize <= 0) {
        throw new IllegalArgumentException(
            "jobseeker.job.scheduling.* debe ser positivo (horizon-days, max-lateness-hours,"
                + " batch-size)");
      }
      java.time.ZoneId.of(zone);
    }
  }

  /**
   * @param savedLimit preguntas guardadas por bolsa (BR-APPQ-12): una defensa contra el abuso, no
   *     una regla de negocio
   */
  public record Questions(@DefaultValue("200") int savedLimit) {}
}
