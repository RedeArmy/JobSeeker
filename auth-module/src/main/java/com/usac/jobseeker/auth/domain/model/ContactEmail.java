package com.usac.jobseeker.auth.domain.model;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Correo de contacto de una cuenta. Valida lo mínimo que protege al envío: sin espacios ni saltos
 * de línea (inyección de cabeceras) y con una sola arroba. Que la dirección exista lo decide el
 * proveedor. Su `toString` no la muestra: es un dato personal y los registros no la llevan
 * (BR-DATA-01).
 */
public record ContactEmail(String value) {

  /** El máximo de una dirección según RFC 5321. */
  public static final int MAX_LENGTH = 320;

  private static final Pattern SHAPE = Pattern.compile("[^\\s@]+@[^\\s@]+");

  public ContactEmail {
    Objects.requireNonNull(value, "value");
    if (value.length() > MAX_LENGTH || !SHAPE.matcher(value).matches()) {
      throw new IllegalArgumentException("correo de contacto con una forma no válida");
    }
  }

  @Override
  public String toString() {
    return "ContactEmail[***]";
  }
}
