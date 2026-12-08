package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import com.usac.jobseeker.job.application.support.EligibilityRulesView;
import com.usac.jobseeker.job.domain.model.EducationLevel;
import com.usac.jobseeker.job.domain.model.EligibilityRule;
import com.usac.jobseeker.job.domain.model.EligibilityRuleDraft;
import com.usac.jobseeker.job.domain.model.EligibilityRuleType;
import com.usac.jobseeker.job.domain.model.LanguageProficiency;
import com.usac.jobseeker.job.domain.model.SalaryPeriod;
import com.usac.jobseeker.job.domain.model.WorkModality;
import com.usac.jobseeker.job.domain.model.WorkSchedule;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

/**
 * El contrato de las reglas de elegibilidad en la API: una sola forma para enviarlas y recibirlas,
 * con los criterios de cada tipo como campos opcionales (ADR-0007). Los que no son del tipo se
 * omiten; si llegan, la regla se rechaza con `FIELD_NOT_FOR_TYPE`.
 */
interface EligibilityRulesContract {

  @Schema(
      description =
          "Una regla de elegibilidad (BR-ELIG-01). Catálogo cerrado; nunca edad, género ni otras"
              + " categorías protegidas.")
  record Rule(
      @Schema(description = "El tipo de regla.") EligibilityRuleType type,
      @Schema(
              description =
                  "Si es `true`, quien la incumple tampoco ve la vacante (BR-ELIG-04). Por defecto"
                      + " solo le impide postular.")
          Boolean hideIfNotEligible,
      @Schema(
              description =
                  "Desactivada no se evalúa ni se borra (BR-ELIG-05). Por defecto `true`.")
          Boolean active,
      @Schema(description = "COUNTRY_OF_RESIDENCE: países admitidos, ISO 3166-1 alfa-2.")
          List<String> countries,
      @Schema(description = "WORK_AUTHORIZATION: país donde debe poder trabajar.", example = "GT")
          String country,
      @Schema(description = "ACADEMIC_LEVEL: nivel mínimo terminado.") EducationLevel minLevel,
      @Schema(description = "YEARS_OF_EXPERIENCE: años mínimos, de 1 a 60.") Integer minYears,
      @Schema(description = "MODALITY: modalidades que acepta la vacante.")
          List<WorkModality> modalities,
      @Schema(description = "AVAILABILITY_SCHEDULE: jornada exigida.") WorkSchedule schedule,
      @Schema(description = "LANGUAGE_PROFICIENCY: código ISO 639-1.", example = "en")
          String language,
      @Schema(description = "LANGUAGE_PROFICIENCY: nivel mínimo.")
          LanguageProficiency minProficiency,
      @Schema(
              description =
                  "SALARY_EXPECTATION: lo más que la vacante puede pagar. Una expectativa en otra"
                      + " moneda o periodo no se compara y se trata como incumplida (BR-ELIG-08).")
          BigDecimal maxAmount,
      @Schema(description = "SALARY_EXPECTATION: moneda ISO 4217.", example = "GTQ")
          String currency,
      @Schema(description = "SALARY_EXPECTATION: periodo del tope.") SalaryPeriod period) {

    EligibilityRuleDraft draft() {
      return new EligibilityRuleDraft(
          type,
          hideIfNotEligible,
          active,
          countries,
          country,
          minLevel,
          minYears,
          modalities,
          schedule,
          language,
          minProficiency,
          maxAmount,
          currency,
          period);
    }

    static Rule from(EligibilityRule r) {
      return new Rule(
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

  @Schema(description = "El conjunto completo de reglas que debe quedar.")
  record Replace(
      @Schema(description = "Hasta 20; reemplaza el conjunto actual.") List<Rule> rules,
      @Schema(description = ApiDocs.VERSION_DESCRIPTION, example = "2") Long version) {

    List<EligibilityRuleDraft> drafts() {
      if (rules == null) {
        return List.of();
      }
      // Una regla nula llega al dominio como nula, que la rechaza con su campo.
      return rules.stream().map(r -> r == null ? null : r.draft()).toList();
    }
  }

  @Schema(description = "Las reglas de una vacante propia, con la versión de la vacante.")
  record Rules(
      @Schema(description = "Identificador de la vacante.") String jobPostingId,
      @Schema(description = "En el orden en que se escribieron.") List<Rule> rules,
      @Schema(description = "La versión a enviar al cambiarlas.", example = "3") long version) {

    static Rules from(EligibilityRulesView view) {
      return new Rules(
          view.posting().id().value().toString(),
          view.rules().stream().map(Rule::from).toList(),
          view.posting().version());
    }
  }
}
