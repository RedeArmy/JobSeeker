package com.usac.jobseeker.job.domain.model;

import java.math.BigDecimal;
import java.util.List;

/**
 * Una regla de elegibilidad tal como llega del cliente, sin validar. Cada tipo usa solo sus campos
 * (ver {@link EligibilityRule}); `hideIfNotEligible` y `active` sin valor son `false` y `true`.
 */
public record EligibilityRuleDraft(
    EligibilityRuleType type,
    Boolean hideIfNotEligible,
    Boolean active,
    List<String> countries,
    String country,
    EducationLevel minLevel,
    Integer minYears,
    List<WorkModality> modalities,
    WorkSchedule schedule,
    String language,
    LanguageProficiency minProficiency,
    BigDecimal maxAmount,
    String currency,
    SalaryPeriod period) {}
