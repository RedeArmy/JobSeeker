package com.usac.jobseeker.job.domain.model;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.rules.FormatRules;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * El conjunto de reglas de elegibilidad de una vacante, validado como un todo antes de guardarse:
 * una regla mal formada rompería la evaluación al postular (TDD de job §6). Sin repetidas y con un
 * tope; solo el idioma admite varias del mismo tipo, una por idioma. El orden es el del reclutador.
 */
public final class EligibilityRules {

  public static final int MAX = 20;

  /** Tope de países admitidos en una regla: más que eso ya no es un filtro. */
  public static final int MAX_COUNTRIES = 50;

  private static final String FIELD_NOT_FOR_TYPE = "FIELD_NOT_FOR_TYPE";

  private EligibilityRules() {}

  /** Valida cada regla y el conjunto; falla una sola vez con todas las violaciones. */
  public static List<EligibilityRule> of(List<EligibilityRuleDraft> drafts) {
    List<FieldViolation> violations = new ArrayList<>();
    List<EligibilityRuleDraft> input = drafts == null ? List.of() : drafts;
    if (input.size() > MAX) {
      throw new ValidationFailedException(
          List.of(new FieldViolation("rules", FormatRules.TOO_MANY)));
    }
    List<EligibilityRule> clean = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (int i = 0; i < input.size(); i++) {
      String field = "rules[" + i + "]";
      EligibilityRule built = build(field, input.get(i), violations);
      if (built != null) {
        if (!seen.add(identity(built))) {
          violations.add(new FieldViolation(field, FormatRules.DUPLICATE));
        }
        clean.add(built);
      }
    }
    if (!violations.isEmpty()) {
      throw new ValidationFailedException(violations);
    }
    return List.copyOf(clean);
  }

  // Dos reglas del mismo tipo serían contradictorias o redundantes, salvo idiomas distintos.
  private static String identity(EligibilityRule rule) {
    return rule.type() == EligibilityRuleType.LANGUAGE_PROFICIENCY
        ? rule.type().name() + ":" + rule.language()
        : rule.type().name();
  }

  private static EligibilityRule build(
      String field, EligibilityRuleDraft d, List<FieldViolation> violations) {
    if (d == null || d.type() == null) {
      violations.add(new FieldViolation(field + ".type", FormatRules.REQUIRED));
      return null;
    }
    int before = violations.size();
    Criteria c = new Criteria();
    switch (d.type()) {
      case COUNTRY_OF_RESIDENCE -> c.countries = countries(field, d.countries(), violations);
      case WORK_AUTHORIZATION ->
          c.country = FormatRules.country(field + ".country", d.country(), true, violations);
      case ACADEMIC_LEVEL -> c.minLevel = required(field + ".minLevel", d.minLevel(), violations);
      case YEARS_OF_EXPERIENCE -> c.minYears = years(field, d.minYears(), violations);
      case MODALITY -> c.modalities = modalities(field, d.modalities(), violations);
      case AVAILABILITY_SCHEDULE ->
          c.schedule = required(field + ".schedule", d.schedule(), violations);
      case LANGUAGE_PROFICIENCY -> {
        c.language = FormatRules.language(field + ".language", d.language(), violations);
        c.minProficiency = required(field + ".minProficiency", d.minProficiency(), violations);
      }
      case RELOCATION_WILLINGNESS -> {
        // Sin criterios: la regla pide disposición a reubicarse.
      }
      case SALARY_EXPECTATION -> salary(field, d, c, violations);
    }
    stray(field, d, violations);
    if (violations.size() != before) {
      return null;
    }
    return new EligibilityRule(
        d.type(),
        Boolean.TRUE.equals(d.hideIfNotEligible()),
        !Boolean.FALSE.equals(d.active()),
        c.countries,
        c.country,
        c.minLevel,
        c.minYears,
        c.modalities,
        c.schedule,
        c.language,
        c.minProficiency,
        c.maxAmount,
        c.currency,
        c.period);
  }

  /** Los criterios que una regla va reuniendo; cada tipo llena solo los suyos. */
  private static final class Criteria {
    private List<String> countries = List.of();
    private String country;
    private EducationLevel minLevel;
    private Integer minYears;
    private List<WorkModality> modalities = List.of();
    private WorkSchedule schedule;
    private String language;
    private LanguageProficiency minProficiency;
    private BigDecimal maxAmount;
    private String currency;
    private SalaryPeriod period;
  }

  private static <T> T required(String field, T value, List<FieldViolation> violations) {
    if (value == null) {
      violations.add(new FieldViolation(field, FormatRules.REQUIRED));
    }
    return value;
  }

  private static List<String> countries(
      String field, List<String> raw, List<FieldViolation> violations) {
    if (raw == null || raw.isEmpty()) {
      violations.add(new FieldViolation(field + ".countries", FormatRules.REQUIRED));
      return List.of();
    }
    if (raw.size() > MAX_COUNTRIES) {
      violations.add(new FieldViolation(field + ".countries", FormatRules.TOO_MANY));
      return List.of();
    }
    Set<String> clean = new LinkedHashSet<>();
    for (int i = 0; i < raw.size(); i++) {
      String code =
          FormatRules.country(field + ".countries[" + i + "]", raw.get(i), true, violations);
      if (code != null) {
        clean.add(code);
      }
    }
    return List.copyOf(clean);
  }

  private static Integer years(String field, Integer years, List<FieldViolation> violations) {
    if (years == null) {
      violations.add(new FieldViolation(field + ".minYears", FormatRules.REQUIRED));
    } else if (years < 1 || years > EligibilityRule.YEARS_MAX) {
      violations.add(new FieldViolation(field + ".minYears", FormatRules.OUT_OF_RANGE));
    }
    return years;
  }

  private static List<WorkModality> modalities(
      String field, List<WorkModality> raw, List<FieldViolation> violations) {
    if (raw == null || raw.isEmpty() || raw.stream().anyMatch(java.util.Objects::isNull)) {
      violations.add(new FieldViolation(field + ".modalities", FormatRules.REQUIRED));
      return List.of();
    }
    // El orden de la escala, sin repetidas: dos listas con lo mismo son la misma regla.
    return List.copyOf(new java.util.TreeSet<>(raw));
  }

  private static void salary(
      String field, EligibilityRuleDraft d, Criteria c, List<FieldViolation> violations) {
    BigDecimal amount = d.maxAmount();
    if (amount == null) {
      violations.add(new FieldViolation(field + ".maxAmount", FormatRules.REQUIRED));
    } else if (amount.signum() <= 0) {
      violations.add(new FieldViolation(field + ".maxAmount", FormatRules.OUT_OF_RANGE));
    }
    c.maxAmount = amount;
    c.currency = FormatRules.currency(field + ".currency", d.currency(), violations);
    if (c.currency == null) {
      violations.add(new FieldViolation(field + ".currency", FormatRules.REQUIRED));
    }
    c.period = required(field + ".period", d.period(), violations);
  }

  // Un criterio ajeno al tipo es un error del cliente: se rechaza en vez de ignorarlo en silencio.
  private static void stray(String field, EligibilityRuleDraft d, List<FieldViolation> violations) {
    Set<EligibilityRuleType> carried = EnumSet.noneOf(EligibilityRuleType.class);
    EligibilityRule.carryIf(
        carried, present(d.countries()), EligibilityRuleType.COUNTRY_OF_RESIDENCE);
    EligibilityRule.carryIf(carried, d.country() != null, EligibilityRuleType.WORK_AUTHORIZATION);
    EligibilityRule.carryIf(carried, d.minLevel() != null, EligibilityRuleType.ACADEMIC_LEVEL);
    EligibilityRule.carryIf(carried, d.minYears() != null, EligibilityRuleType.YEARS_OF_EXPERIENCE);
    EligibilityRule.carryIf(carried, present(d.modalities()), EligibilityRuleType.MODALITY);
    EligibilityRule.carryIf(
        carried, d.schedule() != null, EligibilityRuleType.AVAILABILITY_SCHEDULE);
    EligibilityRule.carryIf(
        carried,
        d.language() != null || d.minProficiency() != null,
        EligibilityRuleType.LANGUAGE_PROFICIENCY);
    EligibilityRule.carryIf(
        carried,
        d.maxAmount() != null || d.currency() != null || d.period() != null,
        EligibilityRuleType.SALARY_EXPECTATION);
    carried.remove(d.type());
    if (!carried.isEmpty()) {
      violations.add(new FieldViolation(field + ".type", FIELD_NOT_FOR_TYPE));
    }
  }

  private static boolean present(List<?> values) {
    return values != null && !values.isEmpty();
  }
}
