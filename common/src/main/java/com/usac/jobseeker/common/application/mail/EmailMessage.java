package com.usac.jobseeker.common.application.mail;

import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Un correo de texto plano listo para enviar (ADR-0022). Ni el destinatario ni el asunto ni las
 * cabeceras admiten saltos de línea: es la inyección de cabeceras (`Bcc:` en el asunto), que aquí
 * se corta en el origen y no depende de cada adaptador. Su `toString` no muestra el destinatario ni
 * el cuerpo: son datos personales (BR-DATA-01).
 *
 * @param headers cabeceras extra, p. ej. `List-Unsubscribe`
 */
public record EmailMessage(String to, String subject, String body, Map<String, String> headers) {

  private static final Pattern LINE_BREAK = Pattern.compile("[\\r\\n]");

  public EmailMessage {
    Objects.requireNonNull(to, "to");
    Objects.requireNonNull(subject, "subject");
    Objects.requireNonNull(body, "body");
    headers = Map.copyOf(Objects.requireNonNull(headers, "headers"));
    if (to.isBlank() || LINE_BREAK.matcher(to).find()) {
      throw new IllegalArgumentException("destinatario no válido");
    }
    if (subject.isBlank() || LINE_BREAK.matcher(subject).find()) {
      throw new IllegalArgumentException("asunto no válido");
    }
    headers.forEach(
        (name, value) -> {
          if (LINE_BREAK.matcher(name).find() || LINE_BREAK.matcher(value).find()) {
            throw new IllegalArgumentException("cabecera no válida");
          }
        });
  }

  @Override
  public String toString() {
    return "EmailMessage[subject=" + subject + ", headers=" + headers.keySet() + "]";
  }
}
