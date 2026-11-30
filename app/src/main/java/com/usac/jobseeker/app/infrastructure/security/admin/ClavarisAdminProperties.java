package com.usac.jobseeker.app.infrastructure.security.admin;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * La API de administración de Clavaris, solo para borrar identidades (BR-DATA-06, ADR-0013).
 *
 * @param baseUrl la raíz de Clavaris, sin la ruta de la organización: el token de una Secret Key se
 *     pide al emisor compartido `{base}/oauth2/token` (ADR-0023 de Clavaris)
 * @param accountDeleteKeyId el `client_id` (`sk_…`) de la Secret Key con solo
 *     `platform:accounts:delete`; sin ella la cascada queda pendiente y reintenta
 * @param accountDeleteKeySecret su secreto
 * @param required si la aplicación debe negarse a arrancar sin los tres anteriores; `true` en
 *     producción, donde anonimizar sin poder borrar la identidad incumple BR-DATA-06
 */
@ConfigurationProperties("jobseeker.auth.clavaris.admin")
public record ClavarisAdminProperties(
    URI baseUrl,
    String accountDeleteKeyId,
    String accountDeleteKeySecret,
    @DefaultValue("false") boolean required,
    @DefaultValue("2s") Duration connectTimeout,
    @DefaultValue("10s") Duration readTimeout) {

  /** Con todo lo necesario para llamar: base, identificador y secreto. */
  public boolean configured() {
    // Una variable vacía llega como URI vacía, no como nula.
    return baseUrl != null
        && !baseUrl.toString().isBlank()
        && accountDeleteKeyId != null
        && !accountDeleteKeyId.isBlank()
        && accountDeleteKeySecret != null
        && !accountDeleteKeySecret.isBlank();
  }
}
