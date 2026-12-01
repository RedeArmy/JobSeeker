package com.usac.jobseeker.app.infrastructure.mail;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Proveedor de correo saliente (ADR-0022). Con `MAIL_HOST` vacío la aplicación arranca y los avisos
 * se omiten. Los tiempos son obligatorios: sin ellos un proveedor colgado retiene el hilo del
 * trabajador de la bandeja (ADR-0020, regla 12).
 *
 * @param username si lo hay, se autentica y exige STARTTLS (Resend: usuario `resend`, 587); sin él
 *     la conexión es plana, que es lo que habla Mailpit en desarrollo
 * @param password la clave de API del proveedor; nunca se escribe en un registro
 * @param from el remitente; debe pertenecer a un dominio verificado en el proveedor
 * @param maxPerMinute tope de envíos por minuto que protege el plan del proveedor; 0 = sin tope
 * @param required con el perfil `prod`, la aplicación no arranca sin proveedor
 */
@ConfigurationProperties("jobseeker.mail")
public record MailProperties(
    String host,
    @DefaultValue("587") int port,
    String username,
    String password,
    String from,
    @DefaultValue("5s") Duration connectTimeout,
    @DefaultValue("10s") Duration readTimeout,
    @DefaultValue("10s") Duration writeTimeout,
    @DefaultValue("30") int maxPerMinute,
    boolean required) {

  public boolean configured() {
    return notBlank(host) && notBlank(from);
  }

  public boolean authenticated() {
    return notBlank(username);
  }

  private static boolean notBlank(String value) {
    return value != null && !value.isBlank();
  }
}
