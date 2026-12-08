package com.usac.jobseeker.job.domain.service;

import com.usac.jobseeker.job.domain.model.CandidateFacts;
import com.usac.jobseeker.job.domain.model.EligibilityFailure;
import com.usac.jobseeker.job.domain.model.EligibilityFailure.Reason;
import com.usac.jobseeker.job.domain.model.EligibilityRule;
import com.usac.jobseeker.job.domain.model.EligibilityVerdict;
import com.usac.jobseeker.job.domain.model.LanguageProficiency;
import java.util.ArrayList;
import java.util.List;

/**
 * Evalúa las reglas activas de una vacante contra los datos de un candidato (TDD de job §6). Es una
 * función pura: no conoce `matching` ni devuelve nada que se parezca a un puntaje (BR-ELIG-06). La
 * misma semántica está en SQL para filtrar el listado (`EligibilitySql`); una prueba compara las
 * dos sobre una matriz de casos para que no se separen.
 */
public final class EligibilityEvaluator {

  private EligibilityEvaluator() {}

  /**
   * Las reglas activas que el candidato incumple. Con una invitación, ninguna: el salto es total
   * para la pareja, nunca por regla (BR-ELIG-10).
   */
  public static EligibilityVerdict evaluate(
      List<EligibilityRule> rules, CandidateFacts facts, boolean invited) {
    if (invited) {
      return new EligibilityVerdict(List.of(), true);
    }
    List<EligibilityFailure> failures = new ArrayList<>();
    for (int i = 0; i < rules.size(); i++) {
      EligibilityRule rule = rules.get(i);
      if (!rule.active()) {
        continue;
      }
      Reason reason = check(rule, facts);
      if (reason != null) {
        failures.add(new EligibilityFailure(i, rule.type(), reason, rule.hideIfNotEligible()));
      }
    }
    return new EligibilityVerdict(failures, false);
  }

  // Nulo si cumple. Un dato ausente incumple siempre (BR-ELIG-08): un perfil incompleto no recibe
  // trato preferente frente a uno que declaró que no cumple.
  private static Reason check(EligibilityRule rule, CandidateFacts f) {
    return switch (rule.type()) {
      case COUNTRY_OF_RESIDENCE ->
          f.countryOfResidence() == null
              ? Reason.MISSING_DATA
              : met(rule.countries().contains(f.countryOfResidence()));
      case WORK_AUTHORIZATION ->
          f.workAuthorizations().isEmpty()
              ? Reason.MISSING_DATA
              : met(f.workAuthorizations().contains(rule.country()));
      case ACADEMIC_LEVEL ->
          f.highestCompletedLevel() == null
              ? Reason.MISSING_DATA
              : met(f.highestCompletedLevel().compareTo(rule.minLevel()) >= 0);
      case YEARS_OF_EXPERIENCE ->
          f.yearsOfExperience() == null
              ? Reason.MISSING_DATA
              : met(f.yearsOfExperience() >= rule.minYears());
      case MODALITY ->
          f.desiredModality() == null
              ? Reason.MISSING_DATA
              : met(rule.modalities().contains(f.desiredModality()));
      case AVAILABILITY_SCHEDULE ->
          f.preferredSchedule() == null
              ? Reason.MISSING_DATA
              : met(f.preferredSchedule() == rule.schedule());
      case LANGUAGE_PROFICIENCY -> language(rule, f);
      case RELOCATION_WILLINGNESS ->
          f.relocationWillingness() == null ? Reason.MISSING_DATA : met(f.relocationWillingness());
      case SALARY_EXPECTATION -> salary(rule, f);
    };
  }

  private static Reason language(EligibilityRule rule, CandidateFacts f) {
    LanguageProficiency declared = f.languages().get(rule.language());
    return declared == null
        ? Reason.MISSING_DATA
        : met(declared.compareTo(rule.minProficiency()) >= 0);
  }

  // BR-MATCH-10: una expectativa en otra moneda o periodo no se convierte ni se compara.
  private static Reason salary(EligibilityRule rule, CandidateFacts f) {
    if (f.salaryMin() == null || f.salaryCurrency() == null || f.salaryPeriod() == null) {
      return Reason.MISSING_DATA;
    }
    if (!f.salaryCurrency().equals(rule.currency()) || f.salaryPeriod() != rule.period()) {
      return Reason.NOT_COMPARABLE;
    }
    return met(f.salaryMin().compareTo(rule.maxAmount()) <= 0);
  }

  private static Reason met(boolean condition) {
    return condition ? null : Reason.NOT_MET;
  }
}
