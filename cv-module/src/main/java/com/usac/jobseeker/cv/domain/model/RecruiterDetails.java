package com.usac.jobseeker.cv.domain.model;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.rules.FormatRules;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Lo que el perfil de reclutador añade al perfil profesional (BR-ACCT-07): empresa o agencia y
 * áreas de especialización, ambas opcionales y de texto libre. Se construye solo por {@link #of},
 * que normaliza y reúne todas las violaciones sin incluir nunca el valor rechazado (BR-DATA-01).
 */
public record RecruiterDetails(String company, List<String> specializations) {

  private static final String AREAS_FIELD = "specializations";

  public static final int COMPANY_MAX = 120;
  public static final int AREA_MAX = 40;
  public static final int MAX_AREAS = 8;

  public static final RecruiterDetails EMPTY = new RecruiterDetails(null, List.of());

  public RecruiterDetails {
    specializations = List.copyOf(specializations);
  }

  /**
   * @param company opcional; un texto en blanco equivale a no haberlo dado
   * @param areas opcionales; las en blanco se descartan y no pueden repetirse sin importar el caso
   * @throws ValidationFailedException con todas las reglas incumplidas
   */
  public static RecruiterDetails of(String company, List<String> areas) {
    List<FieldViolation> violations = new ArrayList<>();
    String name = FormatRules.singleLine("company", company, COMPANY_MAX, false, violations);
    List<String> clean = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (String raw : areas == null ? List.<String>of() : areas) {
      String area = FormatRules.singleLine(AREAS_FIELD, raw, AREA_MAX, false, violations);
      if (area == null) {
        continue;
      }
      if (!seen.add(area.toLowerCase(Locale.ROOT))) {
        violations.add(new FieldViolation(AREAS_FIELD, FormatRules.DUPLICATE));
      } else {
        clean.add(area);
      }
    }
    if (clean.size() > MAX_AREAS) {
      violations.add(new FieldViolation(AREAS_FIELD, FormatRules.TOO_MANY));
    }
    if (!violations.isEmpty()) {
      throw new ValidationFailedException(violations);
    }
    return new RecruiterDetails(name, clean);
  }
}
