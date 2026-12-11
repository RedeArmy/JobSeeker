package com.usac.jobseeker.auth.application.support;

import com.usac.jobseeker.common.application.mail.EmailMessage;
import java.util.Map;
import java.util.Objects;

/**
 * Arma el correo de verificación (ADR-0029 enmienda 1): texto plano en español con el enlace de
 * confirmación y nada más. No lleva el nombre de nadie ni datos de la empresa, porque va a una
 * dirección que aún no se sabe si es de quien la pidió.
 */
public class RecruiterEmailComposer {

  private final String baseUrl;
  private final String confirmPath;

  /**
   * @param baseUrl la URL pública de JobSeeker; vacía = no se pueden armar enlaces
   * @param confirmPath la ruta de la pantalla que confirma; la pone quien la sirve, para que el
   *     enlace no pueda separarse de la ruta real
   */
  public RecruiterEmailComposer(String baseUrl, String confirmPath) {
    this.baseUrl = baseUrl == null ? "" : withoutTrailingSlashes(baseUrl.strip());
    this.confirmPath = Objects.requireNonNull(confirmPath, "confirmPath");
  }

  /** Sin URL pública no hay enlace que poner, y un correo sin enlace no se envía. */
  public boolean ready() {
    return !baseUrl.isEmpty();
  }

  public EmailMessage compose(String to, String token, long validHours) {
    String link = baseUrl + confirmPath + "?t=" + token;
    String body =
        "Hola,\n\nAlguien pidió verificar este correo como tu correo de trabajo en JobSeeker. Si fuiste"
            + " tú, abre este enlace con tu sesión iniciada para confirmarlo:\n\n"
            + link
            + "\n\nEl enlace vale "
            + validHours
            + " horas y solo se puede usar una vez. Si no lo pediste, ignora este correo: no pasa nada"
            + " hasta que alguien lo confirme.\n";
    return new EmailMessage(to, "JobSeeker: confirma tu correo de trabajo", body, Map.of());
  }

  // Un bucle y no una expresión regular (S5852): el valor viene de configuración.
  private static String withoutTrailingSlashes(String value) {
    int end = value.length();
    while (end > 0 && value.charAt(end - 1) == '/') {
      end--;
    }
    return value.substring(0, end);
  }
}
