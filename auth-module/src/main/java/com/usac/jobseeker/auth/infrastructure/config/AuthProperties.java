package com.usac.jobseeker.auth.infrastructure.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Lo configurable del módulo `auth` que no es de la cadena de seguridad (esa vive en `app`).
 *
 * @param accountDeletion el ciclo de eliminación de la cuenta (BR-DATA-04, ADR-0013)
 * @param legal los documentos que toda cuenta debe aceptar (TD-052)
 * @param notifications los correos de aviso (ADR-0022)
 * @param verification las vías nuevas de verificación del reclutador (ADR-0029 enmienda 1)
 */
@ConfigurationProperties("jobseeker.auth")
public record AuthProperties(
    @DefaultValue AccountDeletion accountDeletion,
    @DefaultValue Legal legal,
    @DefaultValue Notifications notifications,
    @DefaultValue Verification verification) {

  /**
   * @param baseUrl la URL pública de JobSeeker, de la que salen los enlaces del correo; vacía, los
   *     avisos no salen por correo
   * @param unsubscribeKey clave con la que se firman las fichas de baja; vacía, ídem
   * @param requireVerifiedEmail solo se escribe a direcciones que Clavaris dice verificadas
   *     (ADR-0022, decisión 3); apagarlo es solo para desarrollo
   * @param required si es verdadero (perfil `prod`), la aplicación no arranca sin lo anterior
   * @param groupWindow cuánto absorbe un aviso agrupable sin leer a los siguientes de su tipo
   *     (TD-061); una hora por defecto, `0s` no agrupa
   * @param deliveryRetention cuánto se conserva el registro de una entrega ya cerrada (TD-080); 90
   *     días por defecto, a confirmar en la política de privacidad
   * @param deliveryPurgeBatchSize filas que borra cada tanda de la purga
   * @param deliveryPurgeMaxBatches tandas como máximo por pasada
   */
  public record Notifications(
      String baseUrl,
      String unsubscribeKey,
      @DefaultValue("true") boolean requireVerifiedEmail,
      boolean required,
      @DefaultValue("1h") Duration groupWindow,
      @DefaultValue("90d") Duration deliveryRetention,
      @DefaultValue("1000") int deliveryPurgeBatchSize,
      @DefaultValue("50") int deliveryPurgeMaxBatches) {}

  /**
   * @param genericDomains los dominios que no verifican a nadie; un operador no puede aprobarlos
   *     para una empresa
   * @param maxEndorsements avales activos que puede dar una persona (D22); 5 por omisión
   * @param challengeValidity cuánto vale el enlace del correo; 24 horas por omisión
   * @param maxChallengesPerDay desafíos que una cuenta puede pedir por día; 5 por omisión
   * @param expiryBatchSize desafíos que vence cada pasada
   */
  public record Verification(
      @DefaultValue({
            "gmail.com",
            "googlemail.com",
            "hotmail.com",
            "hotmail.es",
            "outlook.com",
            "outlook.es",
            "live.com",
            "msn.com",
            "yahoo.com",
            "yahoo.es",
            "icloud.com",
            "me.com",
            "aol.com",
            "proton.me",
            "protonmail.com",
            "gmx.com",
            "mail.com"
          })
          java.util.List<String> genericDomains,
      @DefaultValue("5") int maxEndorsements,
      @DefaultValue("24h") Duration challengeValidity,
      @DefaultValue("5") int maxChallengesPerDay,
      @DefaultValue("100") int expiryBatchSize) {

    public Verification {
      if (maxEndorsements <= 0 || maxChallengesPerDay <= 0 || expiryBatchSize <= 0) {
        throw new IllegalArgumentException(
            "jobseeker.auth.verification.* debe ser positivo (max-endorsements,"
                + " max-challenges-per-day, expiry-batch-size)");
      }
      if (challengeValidity.isZero() || challengeValidity.isNegative()) {
        throw new IllegalArgumentException(
            "jobseeker.auth.verification.challenge-validity debe ser positivo");
      }
      genericDomains = java.util.List.copyOf(genericDomains);
    }
  }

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
