package com.usac.jobseeker.app.infrastructure.observability;

import java.util.regex.Pattern;

/**
 * Red de seguridad contra datos personales en los registros (TD-069, BR-DATA-01): enmascara lo que
 * un mensaje o una traza de pila puedan arrastrar sin que nadie lo decida. PostgreSQL repite en sus
 * errores los valores que rechaza (`Key (email)=(a@b.c)`, `invalid input syntax … "texto"`), y esos
 * textos viajan dentro de la excepción. Es defensa en profundidad: no sustituye la disciplina de no
 * escribir datos personales en los mensajes.
 */
public final class LogScrubber {

  private static final Pattern JWT =
      Pattern.compile("eyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]*");
  private static final Pattern AUTHORIZATION =
      Pattern.compile("(?i)\\b(bearer|basic)\\s+[A-Za-z0-9._~+/=-]{8,}");
  // Cuantificadores posesivos: sin retroceso, así una línea larga sin `@` no cuesta tiempo
  // cuadrático.
  private static final Pattern EMAIL =
      Pattern.compile("[A-Za-z0-9._%+-]++@[A-Za-z0-9-]++(?:\\.[A-Za-z0-9-]++)++");
  // `Key (columna)=(valor) already exists`: el valor es el dato rechazado.
  private static final Pattern KEY_VALUE =
      Pattern.compile("Key \\([^)\\n]*\\)=\\([^\\n]*?\\)(?= |$|\\.)");
  // La línea de detalle de PostgreSQL (en inglés o español) repite valores.
  private static final Pattern DETAIL = Pattern.compile("(?m)^(\\s*)(Detail|Detalle):.*$");
  private static final Pattern INVALID_INPUT =
      Pattern.compile("(invalid input (?:syntax|value) for(?: type)? [\\w ]+: )\"[^\"\\n]*\"");
  private static final Pattern CONVERSION_VALUE = Pattern.compile("(for value )'[^'\\n]*'");

  private static final String OMITTED = "[omitido]";
  // «bearer » más al menos 8 caracteres de credencial: más corto no puede ser una cabecera.
  private static final int MIN_AUTHORIZATION_LENGTH = 8;

  private LogScrubber() {}

  /** Devuelve el texto con los datos personales y los valores de la base enmascarados. */
  public static String scrub(String text) {
    if (text == null || text.isEmpty()) {
      return text;
    }
    String out = text;
    if (out.indexOf('@') >= 0) {
      out = EMAIL.matcher(out).replaceAll("[correo]");
    }
    if (out.contains("eyJ")) {
      out = JWT.matcher(out).replaceAll("[jwt]");
    }
    if (out.length() > MIN_AUTHORIZATION_LENGTH) {
      out = AUTHORIZATION.matcher(out).replaceAll("$1 [redactado]");
    }
    if (out.contains("Key (")) {
      out = KEY_VALUE.matcher(out).replaceAll("Key (…)=(…)");
    }
    if (out.contains("Detail:") || out.contains("Detalle:")) {
      out = DETAIL.matcher(out).replaceAll("$1Detail: " + OMITTED);
    }
    if (out.contains("invalid input")) {
      out = INVALID_INPUT.matcher(out).replaceAll("$1\"" + OMITTED + "\"");
    }
    if (out.contains("for value '")) {
      out = CONVERSION_VALUE.matcher(out).replaceAll("$1'" + OMITTED + "'");
    }
    return out;
  }
}
