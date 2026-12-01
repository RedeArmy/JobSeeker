package com.usac.jobseeker.auth.application.support;

import com.usac.jobseeker.auth.domain.model.NoticeType;
import com.usac.jobseeker.common.application.mail.EmailMessage;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Arma el correo de un aviso (ADR-0022, decisión 6): texto plano en español con la frase del aviso,
 * el enlace a la aplicación y, si el aviso se puede apagar, la baja de un clic con las cabeceras de
 * RFC 8058. Nunca lleva datos de otra persona. El HTML con plantilla llegará con la nueva interfaz.
 */
public class NoticeEmailComposer {

  private static final String UNSUBSCRIBE_PATH = "/notificaciones/baja?t=";
  private static final String PREFERENCES_PATH = "/app/account/notifications";

  private final String baseUrl;
  private final UnsubscribeTokenPort tokens;

  /**
   * @param baseUrl la URL pública de JobSeeker; vacía = no se pueden armar enlaces
   */
  public NoticeEmailComposer(String baseUrl, UnsubscribeTokenPort tokens) {
    this.baseUrl = baseUrl == null ? "" : withoutTrailingSlashes(baseUrl.strip());
    this.tokens = Objects.requireNonNull(tokens, "tokens");
  }

  /** Sin URL pública no hay enlaces que poner, y un correo sin enlaces ni baja no se envía. */
  public boolean ready() {
    return !baseUrl.isEmpty();
  }

  public EmailMessage compose(String to, AccountId account, NoticeType type) {
    NoticeTexts.Text text = NoticeTexts.of(type);
    StringBuilder body = new StringBuilder(512);
    body.append("Hola,\n\n")
        .append(text.sentence())
        .append("\n\nEntra a JobSeeker para verlo: ")
        .append(baseUrl)
        .append("/app/home\n\n--\n");
    Map<String, String> headers = new LinkedHashMap<>();
    if (type.mandatory()) {
      body.append(
          "Te enviamos este aviso siempre porque cambia lo que puedes hacer en tu cuenta.\n");
    } else {
      String unsubscribe = baseUrl + UNSUBSCRIBE_PATH + tokens.issue(account, type.category());
      body.append("Si no quieres recibir este tipo de correos, date de baja aquí: ")
          .append(unsubscribe)
          .append('\n');
      headers.put("List-Unsubscribe", "<" + unsubscribe + ">");
      headers.put("List-Unsubscribe-Post", "List-Unsubscribe=One-Click");
    }
    body.append("Gestiona tus avisos en ").append(baseUrl).append(PREFERENCES_PATH).append('\n');
    return new EmailMessage(to, "JobSeeker: " + text.subject(), body.toString(), headers);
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
