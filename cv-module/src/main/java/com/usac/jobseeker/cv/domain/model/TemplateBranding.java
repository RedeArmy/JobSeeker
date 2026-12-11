package com.usac.jobseeker.cv.domain.model;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.rules.FormatRules;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Lo que una plantilla de marca cambia en un CV (BR-CVGEN-01): su nombre interno, el nombre de
 * empresa que se muestra, dos colores y un pie de una línea. Se construye solo por {@link #of}, que
 * normaliza y reúne todas las violaciones sin incluir nunca el valor rechazado (BR-DATA-01). Los
 * colores son `#rrggbb` y nada más: es lo único que llega a la hoja de estilos del PDF.
 */
public record TemplateBranding(
    String name, String displayName, String primaryColor, String secondaryColor, String footer) {

  public static final int NAME_MAX = 80;
  public static final int DISPLAY_NAME_MAX = 120;
  public static final int FOOTER_MAX = 200;
  public static final String DEFAULT_PRIMARY = "#1f2937";
  public static final String DEFAULT_SECONDARY = "#6b7280";

  private static final Pattern HEX = Pattern.compile("#[0-9a-fA-F]{6}");

  /**
   * @param primary vacío equivale al color por omisión
   * @throws ValidationFailedException con todas las reglas incumplidas
   */
  public static TemplateBranding of(
      String name, String displayName, String primary, String secondary, String footer) {
    List<FieldViolation> violations = new ArrayList<>();
    String title = FormatRules.singleLine("name", name, NAME_MAX, true, violations);
    String shown =
        FormatRules.singleLine("displayName", displayName, DISPLAY_NAME_MAX, false, violations);
    String line = FormatRules.singleLine("footer", footer, FOOTER_MAX, false, violations);
    String first = color("primaryColor", primary, DEFAULT_PRIMARY, violations);
    String second = color("secondaryColor", secondary, DEFAULT_SECONDARY, violations);
    if (!violations.isEmpty()) {
      throw new ValidationFailedException(violations);
    }
    return new TemplateBranding(title, shown, first, second, line);
  }

  private static String color(
      String field, String raw, String fallback, List<FieldViolation> violations) {
    if (raw == null || raw.isBlank()) {
      return fallback;
    }
    String value = raw.strip();
    if (!HEX.matcher(value).matches()) {
      violations.add(new FieldViolation(field, "INVALID"));
      return fallback;
    }
    return value.toLowerCase(Locale.ROOT);
  }
}
