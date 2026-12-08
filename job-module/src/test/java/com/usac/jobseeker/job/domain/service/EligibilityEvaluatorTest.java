package com.usac.jobseeker.job.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.job.domain.model.CandidateFacts;
import com.usac.jobseeker.job.domain.model.EducationLevel;
import com.usac.jobseeker.job.domain.model.EligibilityCases;
import com.usac.jobseeker.job.domain.model.EligibilityFailure;
import com.usac.jobseeker.job.domain.model.EligibilityFailure.Reason;
import com.usac.jobseeker.job.domain.model.EligibilityRule;
import com.usac.jobseeker.job.domain.model.EligibilityRuleType;
import com.usac.jobseeker.job.domain.model.EligibilityVerdict;
import com.usac.jobseeker.job.domain.model.LanguageProficiency;
import com.usac.jobseeker.job.domain.model.SalaryPeriod;
import com.usac.jobseeker.job.domain.model.WorkModality;
import com.usac.jobseeker.job.domain.model.WorkSchedule;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** La evaluación de cada regla (TDD de job §6, BR-ELIG-02, 03, 08 y 10). */
class EligibilityEvaluatorTest {

  private static final List<EligibilityRule> RULES = EligibilityCases.rules();

  @Test
  void aProfileThatMeetsEveryRuleIsEligibleAndNotHidden() {
    EligibilityVerdict verdict =
        EligibilityEvaluator.evaluate(RULES, EligibilityCases.fits(), false);

    assertThat(verdict.eligible()).isTrue();
    assertThat(verdict.hidden()).isFalse();
  }

  // BR-ELIG-08: sin perfil no hay dato, y cada regla se incumple por eso.
  @Test
  void withoutAProfileEveryRuleFailsForMissingData() {
    EligibilityVerdict verdict = EligibilityEvaluator.evaluate(RULES, CandidateFacts.NONE, false);

    assertThat(verdict.failures()).hasSize(RULES.size());
    assertThat(verdict.failures())
        .extracting(EligibilityFailure::reason)
        .containsOnly(Reason.MISSING_DATA);
    assertThat(verdict.failures())
        .extracting(EligibilityFailure::position)
        .containsExactly(0, 1, 2, 3, 4, 5, 6, 7, 8, 9);
  }

  @Test
  void eachRuleFailsJustBelowItsThreshold() {
    CandidateFacts below =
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
            SalaryPeriod.MONTH);

    EligibilityVerdict verdict = EligibilityEvaluator.evaluate(RULES, below, false);

    assertThat(verdict.failures()).hasSize(RULES.size());
    assertThat(verdict.failures())
        .extracting(EligibilityFailure::reason)
        .containsOnly(Reason.NOT_MET);
  }

  // BR-MATCH-10: otra moneda o periodo no se convierte; por BR-ELIG-08 cuenta como incumplida.
  @Test
  void aSalaryInAnotherCurrencyOrPeriodIsNotComparable() {
    EligibilityRule salary = RULES.get(9);
    CandidateFacts dollars = withSalary("100", "USD", SalaryPeriod.MONTH);
    CandidateFacts yearly = withSalary("100", "GTQ", SalaryPeriod.YEAR);

    assertThat(EligibilityEvaluator.evaluate(List.of(salary), dollars, false).failures())
        .extracting(EligibilityFailure::reason)
        .containsExactly(Reason.NOT_COMPARABLE);
    assertThat(EligibilityEvaluator.evaluate(List.of(salary), yearly, false).failures())
        .extracting(EligibilityFailure::reason)
        .containsExactly(Reason.NOT_COMPARABLE);
    assertThat(
            EligibilityEvaluator.evaluate(
                    List.of(salary), withSalary("12000.50", "GTQ", SalaryPeriod.MONTH), false)
                .eligible())
        .isTrue();
  }

  // BR-ELIG-10: la invitación salta todas, nunca una por una.
  @Test
  void anInvitationSkipsEveryRule() {
    EligibilityVerdict verdict = EligibilityEvaluator.evaluate(RULES, CandidateFacts.NONE, true);

    assertThat(verdict.eligible()).isTrue();
    assertThat(verdict.invited()).isTrue();
  }

  // BR-ELIG-05: una regla desactivada no se evalúa; las posiciones siguen siendo las de la vacante.
  @Test
  void anInactiveRuleIsSkippedAndPositionsAreThoseOfThePosting() {
    EligibilityRule inactive = deactivated(RULES.get(0));
    EligibilityRule relocation = RULES.get(8);

    EligibilityVerdict verdict =
        EligibilityEvaluator.evaluate(List.of(inactive, relocation), CandidateFacts.NONE, false);

    assertThat(verdict.failures())
        .containsExactly(
            new EligibilityFailure(
                1, EligibilityRuleType.RELOCATION_WILLINGNESS, Reason.MISSING_DATA, true));
  }

  // BR-ELIG-04: solo oculta la vacante una regla incumplida que lo pide.
  @Test
  void onlyAFailedRuleThatAsksToHideHidesThePosting() {
    EligibilityRule blocking = notHiding(RULES.get(8));

    EligibilityVerdict verdict =
        EligibilityEvaluator.evaluate(List.of(blocking), CandidateFacts.NONE, false);

    assertThat(verdict.eligible()).isFalse();
    assertThat(verdict.hidden()).isFalse();
  }

  private static CandidateFacts withSalary(String amount, String currency, SalaryPeriod period) {
    CandidateFacts f = EligibilityCases.fits();
    return new CandidateFacts(
        f.countryOfResidence(),
        f.workAuthorizations(),
        f.highestCompletedLevel(),
        f.yearsOfExperience(),
        f.desiredModality(),
        f.preferredSchedule(),
        f.languages(),
        f.relocationWillingness(),
        new BigDecimal(amount),
        currency,
        period);
  }

  private static EligibilityRule deactivated(EligibilityRule r) {
    return copy(r, r.hideIfNotEligible(), false);
  }

  private static EligibilityRule notHiding(EligibilityRule r) {
    return copy(r, false, r.active());
  }

  private static EligibilityRule copy(EligibilityRule r, boolean hide, boolean active) {
    return new EligibilityRule(
        r.type(),
        hide,
        active,
        r.countries(),
        r.country(),
        r.minLevel(),
        r.minYears(),
        r.modalities(),
        r.schedule(),
        r.language(),
        r.minProficiency(),
        r.maxAmount(),
        r.currency(),
        r.period());
  }
}
