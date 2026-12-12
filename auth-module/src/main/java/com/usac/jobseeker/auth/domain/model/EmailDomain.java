package com.usac.jobseeker.auth.domain.model;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Un dominio de correo de una empresa (ADR-0024 enmienda 1). Se escribe en minúsculas y sin `@`, y
 * **no puede ser genérico**: un correo de `gmail.com` no prueba que alguien trabaje en una empresa,
 * y aprobarlo sería verificar a cualquiera. Se construye solo por {@link #of}.
 */
public record EmailDomain(String value) {

  public static final int MAX_LENGTH = 253;

  private static final int MAX_LABEL_LENGTH = 63;
  private static final int MIN_LABELS = 2;

  /**
   * @param raw lo que escribió el operador; se aceptan espacios alrededor y mayúsculas
   * @param generic los dominios que no verifican a nadie, en minúsculas
   * @throws ValidationFailedException `INVALID` si no es un dominio, `GENERIC` si es genérico
   */
  public static EmailDomain of(String raw, Set<String> generic) {
    String value = raw == null ? "" : raw.strip().toLowerCase(Locale.ROOT);
    if (value.length() > MAX_LENGTH || !hasDomainShape(value)) {
      throw new ValidationFailedException(List.of(new FieldViolation("domain", "INVALID")));
    }
    if (generic.contains(value)) {
      throw new ValidationFailedException(List.of(new FieldViolation("domain", "GENERIC")));
    }
    return new EmailDomain(value);
  }

  // Se recorre por etiquetas en vez de una expresión regular: sin retroceso no hay ReDoS sobre lo
  // que escribe un operador. Dos o más etiquetas de letras, dígitos y guiones, sin guion en los
  // extremos.
  private static boolean hasDomainShape(String value) {
    String[] labels = value.split("\\.", -1);
    if (labels.length < MIN_LABELS) {
      return false;
    }
    for (String label : labels) {
      if (!isLabel(label)) {
        return false;
      }
    }
    return true;
  }

  private static boolean isLabel(String label) {
    int length = label.length();
    if (length == 0
        || length > MAX_LABEL_LENGTH
        || label.charAt(0) == '-'
        || label.charAt(length - 1) == '-') {
      return false;
    }
    return label
        .chars()
        .allMatch(c -> (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '-');
  }

  /**
   * El dominio de una dirección, o vacío si no tiene la forma `parte@dominio`. Se toma lo que sigue
   * a la **última** arroba: `a@b@dominio.com` no es una dirección válida y no se interpreta.
   */
  public static Optional<String> domainOf(String address) {
    if (address == null) {
      return Optional.empty();
    }
    String value = address.strip();
    int at = value.lastIndexOf('@');
    if (at <= 0 || at != value.indexOf('@') || at == value.length() - 1) {
      return Optional.empty();
    }
    return Optional.of(value.substring(at + 1).toLowerCase(Locale.ROOT));
  }
}
