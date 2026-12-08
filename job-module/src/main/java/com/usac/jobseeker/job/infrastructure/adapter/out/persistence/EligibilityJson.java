package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.job.domain.model.CandidateFacts;
import com.usac.jobseeker.job.domain.model.EducationLevel;
import com.usac.jobseeker.job.domain.model.EligibilityRule;
import com.usac.jobseeker.job.domain.model.EligibilityRuleType;
import com.usac.jobseeker.job.domain.model.LanguageProficiency;
import com.usac.jobseeker.job.domain.model.SalaryPeriod;
import com.usac.jobseeker.job.domain.model.WorkModality;
import com.usac.jobseeker.job.domain.model.WorkSchedule;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * La forma en JSON de los criterios de una regla (`eligibility_rules.criteria`, ADR-0007) y de los
 * datos del candidato que lee el filtro del listado ({@link EligibilitySql}). Las claves son el
 * contrato entre los dos: un cambio aquí sin cambiar el SQL lo rompe, y la prueba de paridad lo
 * detecta. Solo se escriben las claves con valor, así que una regla guardada no lleva criterios
 * ajenos a su tipo.
 */
final class EligibilityJson {

  private static final ObjectMapper MAPPER = JsonMapper.builder().build();

  private static final String COUNTRIES = "countries";
  private static final String COUNTRY = "country";
  private static final String MIN_LEVEL = "minLevel";
  private static final String MIN_YEARS = "minYears";
  private static final String MODALITIES = "modalities";
  private static final String SCHEDULE = "schedule";
  private static final String LANGUAGE = "language";
  private static final String MIN_PROFICIENCY = "minProficiency";
  private static final String MAX_AMOUNT = "maxAmount";
  private static final String CURRENCY = "currency";
  private static final String PERIOD = "period";

  private EligibilityJson() {}

  /** Los criterios de la regla, solo los de su tipo. */
  static String criteria(EligibilityRule rule) {
    Map<String, Object> out = new LinkedHashMap<>();
    if (!rule.countries().isEmpty()) {
      out.put(COUNTRIES, rule.countries());
    }
    put(out, COUNTRY, rule.country());
    put(out, MIN_LEVEL, rule.minLevel());
    put(out, MIN_YEARS, rule.minYears());
    if (!rule.modalities().isEmpty()) {
      out.put(MODALITIES, rule.modalities().stream().map(Enum::name).toList());
    }
    put(out, SCHEDULE, rule.schedule());
    put(out, LANGUAGE, rule.language());
    put(out, MIN_PROFICIENCY, rule.minProficiency());
    put(out, MAX_AMOUNT, rule.maxAmount());
    put(out, CURRENCY, rule.currency());
    put(out, PERIOD, rule.period());
    return MAPPER.writeValueAsString(out);
  }

  /**
   * Reconstruye la regla guardada; el constructor vuelve a exigir que sea coherente con su tipo.
   */
  static EligibilityRule rule(
      EligibilityRuleType type, boolean hide, boolean active, String criteriaJson) {
    JsonNode c = MAPPER.readTree(criteriaJson);
    List<String> countries = new ArrayList<>();
    c.path(COUNTRIES).forEach(node -> countries.add(node.asString()));
    List<WorkModality> modalities = new ArrayList<>();
    c.path(MODALITIES).forEach(node -> modalities.add(WorkModality.valueOf(node.asString())));
    return new EligibilityRule(
        type,
        hide,
        active,
        countries,
        text(c, COUNTRY),
        enumOf(EducationLevel.class, text(c, MIN_LEVEL)),
        c.has(MIN_YEARS) ? c.get(MIN_YEARS).asInt() : null,
        modalities,
        enumOf(WorkSchedule.class, text(c, SCHEDULE)),
        text(c, LANGUAGE),
        enumOf(LanguageProficiency.class, text(c, MIN_PROFICIENCY)),
        c.has(MAX_AMOUNT) ? new BigDecimal(c.get(MAX_AMOUNT).asString()) : null,
        text(c, CURRENCY),
        enumOf(SalaryPeriod.class, text(c, PERIOD)));
  }

  /**
   * Los datos del candidato para el filtro SQL. Un dato no declarado no aparece, y el SQL lo lee
   * como nulo: la regla que lo necesita se incumple (BR-ELIG-08).
   */
  static String facts(CandidateFacts f) {
    Map<String, Object> out = new LinkedHashMap<>();
    put(out, COUNTRY, f.countryOfResidence());
    out.put("authorizations", List.copyOf(f.workAuthorizations()));
    put(out, "level", f.highestCompletedLevel());
    put(out, "years", f.yearsOfExperience());
    put(out, "modality", f.desiredModality());
    put(out, SCHEDULE, f.preferredSchedule());
    Map<String, String> languages = new LinkedHashMap<>();
    f.languages().forEach((code, level) -> languages.put(code, level.name()));
    out.put("languages", languages);
    put(out, "relocation", f.relocationWillingness());
    put(out, "salaryMin", f.salaryMin());
    put(out, "salaryCurrency", f.salaryCurrency());
    put(out, "salaryPeriod", f.salaryPeriod());
    return MAPPER.writeValueAsString(out);
  }

  // Los importes viajan como texto para no perder decimales al pasar por un `double`.
  private static void put(Map<String, Object> out, String key, Object value) {
    if (value instanceof Enum<?> e) {
      out.put(key, e.name());
    } else if (value instanceof BigDecimal amount) {
      out.put(key, amount.toPlainString());
    } else if (value != null) {
      out.put(key, value);
    }
  }

  private static String text(JsonNode node, String key) {
    return node.has(key) ? node.get(key).asString() : null;
  }

  private static <E extends Enum<E>> E enumOf(Class<E> type, String name) {
    return name == null ? null : Enum.valueOf(type, name);
  }
}
