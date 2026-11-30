package com.usac.jobseeker.auth.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Lo configurable del módulo `auth` que no es de la cadena de seguridad (esa vive en `app`).
 *
 * @param accountDeletion el ciclo de eliminación de la cuenta (BR-DATA-04, ADR-0013)
 * @param legal los documentos que toda cuenta debe aceptar (TD-052)
 */
@ConfigurationProperties("jobseeker.auth")
public record AuthProperties(
    @DefaultValue AccountDeletion accountDeletion, @DefaultValue Legal legal) {

  /**
   * @param gracePeriodDays días durante los que un login cancela la eliminación; 30 por defecto
   *     (ADR-0013), de 1 a 365 (`AccountDeletionPolicy`)
   * @param erasureRetryBatchSize borrados pendientes en Clavaris que reintenta cada pasada
   */
  public record AccountDeletion(
      @DefaultValue("30") int gracePeriodDays, @DefaultValue("200") int erasureRetryBatchSize) {}

  /**
   * Los términos y la política de privacidad. Sin versión, el documento no se exige: así se
   * despliega hoy, porque los textos de `docs/06-operational/` son borradores sin revisión legal.
   */
  public record Legal(@DefaultValue Document terms, @DefaultValue Document privacy) {}

  /**
   * @param version la versión publicada y revisada (p. ej. `2026-12-01`); vacía = no se exige
   * @param url dónde se publicó; obligatoria si hay versión
   */
  public record Document(String version, String url) {

    public boolean required() {
      return version != null && !version.isBlank();
    }
  }
}
