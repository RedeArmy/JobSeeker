package com.usac.jobseeker.job.domain.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Una matriz de reglas y perfiles que cubre cada tipo con su dato ausente, en el límite, por debajo
 * y por encima: la comparten la prueba del evaluador y la de paridad con el SQL del listado.
 */
public final class EligibilityCases {

  private EligibilityCases() {}

  /** Una regla de cada tipo, todas ocultando la vacante, más una segunda de idioma. */
  public static List<EligibilityRule> rules() {
    return List.of(
        rule(EligibilityRuleType.COUNTRY_OF_RESIDENCE, d -> d.countries = List.of("GT", "SV")),
        rule(EligibilityRuleType.WORK_AUTHORIZATION, d -> d.country = "US"),
        rule(EligibilityRuleType.ACADEMIC_LEVEL, d -> d.minLevel = EducationLevel.BACHELOR),
        rule(EligibilityRuleType.YEARS_OF_EXPERIENCE, d -> d.minYears = 3),
        rule(
            EligibilityRuleType.MODALITY,
            d -> d.modalities = List.of(WorkModality.REMOTE, WorkModality.HYBRID)),
        rule(EligibilityRuleType.AVAILABILITY_SCHEDULE, d -> d.schedule = WorkSchedule.FULL_TIME),
        rule(
            EligibilityRuleType.LANGUAGE_PROFICIENCY,
            d -> {
              d.language = "en";
              d.minProficiency = LanguageProficiency.B2;
            }),
        rule(
            EligibilityRuleType.LANGUAGE_PROFICIENCY,
            d -> {
              d.language = "fr";
              d.minProficiency = LanguageProficiency.NATIVE;
            }),
        rule(EligibilityRuleType.RELOCATION_WILLINGNESS, d -> {}),
        rule(
            EligibilityRuleType.SALARY_EXPECTATION,
            d -> {
              d.maxAmount = new BigDecimal("12000.50");
              d.currency = "GTQ";
              d.period = SalaryPeriod.MONTH;
            }));
  }

  /** Perfiles que caen a cada lado de cada regla. */
  public static List<CandidateFacts> facts() {
    List<CandidateFacts> all = new ArrayList<>();
    all.add(CandidateFacts.NONE);
    all.add(fits());
    all.add(
        new CandidateFacts(
            "MX",
            Set.of("GT"),
            EducationLevel.TECHNICAL,
            2.99,
            WorkModality.ONSITE,
            WorkSchedule.PART_TIME,
            Map.of("en", LanguageProficiency.B1, "fr", LanguageProficiency.C2),
            false,
            new BigDecimal("12000.51"),
            "GTQ",
            SalaryPeriod.MONTH));
    all.add(
        new CandidateFacts(
            "SV",
            Set.of("US", "GT"),
            EducationLevel.DOCTORATE,
            3.0,
            WorkModality.HYBRID,
            WorkSchedule.FULL_TIME,
            Map.of("en", LanguageProficiency.NATIVE),
            true,
            new BigDecimal("12000.50"),
            "USD",
            SalaryPeriod.MONTH));
    all.add(
        new CandidateFacts(
            "GT",
            Set.of(),
            EducationLevel.BACHELOR,
            null,
            null,
            null,
            Map.of(),
            null,
            new BigDecimal("100"),
            "GTQ",
            SalaryPeriod.YEAR));
    return all;
  }

  /** Cumple todas las reglas de {@link #rules()}. */
  public static CandidateFacts fits() {
    return new CandidateFacts(
        "GT",
        Set.of("US"),
        EducationLevel.BACHELOR,
        3.5,
        WorkModality.REMOTE,
        WorkSchedule.FULL_TIME,
        Map.of("en", LanguageProficiency.B2, "fr", LanguageProficiency.NATIVE),
        true,
        new BigDecimal("9000"),
        "GTQ",
        SalaryPeriod.MONTH);
  }

  /** Criterios mutables para armar una regla en una línea. */
  public static final class Draft {
    public List<String> countries;
    public String country;
    public EducationLevel minLevel;
    public Integer minYears;
    public List<WorkModality> modalities;
    public WorkSchedule schedule;
    public String language;
    public LanguageProficiency minProficiency;
    public BigDecimal maxAmount;
    public String currency;
    public SalaryPeriod period;
  }

  public static EligibilityRule rule(
      EligibilityRuleType type, java.util.function.Consumer<Draft> criteria) {
    Draft d = new Draft();
    criteria.accept(d);
    return new EligibilityRule(
        type,
        true,
        true,
        d.countries,
        d.country,
        d.minLevel,
        d.minYears,
        d.modalities,
        d.schedule,
        d.language,
        d.minProficiency,
        d.maxAmount,
        d.currency,
        d.period);
  }

  /** El borrador equivalente a una regla ya construida, para probar la validación. */
  public static EligibilityRuleDraft draftOf(EligibilityRule r) {
    return new EligibilityRuleDraft(
        r.type(),
        r.hideIfNotEligible(),
        r.active(),
        r.countries().isEmpty() ? null : r.countries(),
        r.country(),
        r.minLevel(),
        r.minYears(),
        r.modalities().isEmpty() ? null : r.modalities(),
        r.schedule(),
        r.language(),
        r.minProficiency(),
        r.maxAmount(),
        r.currency(),
        r.period());
  }
}
