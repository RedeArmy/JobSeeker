package com.usac.jobseeker.job.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/** La forma de cada regla se valida antes de guardarse (TDD de job §6, BR-ELIG-01). */
class EligibilityRulesTest {

  private static EligibilityRuleDraft draft(EligibilityRuleType type) {
    return new EligibilityRuleDraft(
        type, null, null, null, null, null, null, null, null, null, null, null, null, null);
  }

  private static List<FieldViolation> violationsOf(List<EligibilityRuleDraft> drafts) {
    try {
      EligibilityRules.of(drafts);
    } catch (ValidationFailedException failure) {
      return failure.violations();
    }
    throw new AssertionError("se esperaba un rechazo");
  }

  @Test
  void everyRuleOfTheCatalogRoundTripsThroughItsDraft() {
    List<EligibilityRule> rules = EligibilityCases.rules();
    List<EligibilityRule> built =
        EligibilityRules.of(rules.stream().map(EligibilityCases::draftOf).toList());

    assertThat(built).isEqualTo(rules);
  }

  @Test
  void aRuleWithoutItsCriteriaIsRejectedNamingTheMissingField() {
    List<FieldViolation> violations =
        violationsOf(
            List.of(
                draft(EligibilityRuleType.COUNTRY_OF_RESIDENCE),
                draft(EligibilityRuleType.LANGUAGE_PROFICIENCY),
                draft(EligibilityRuleType.SALARY_EXPECTATION)));

    assertThat(violations)
        .extracting(FieldViolation::field)
        .contains(
            "rules[0].countries",
            "rules[1].language",
            "rules[1].minProficiency",
            "rules[2].maxAmount",
            "rules[2].currency",
            "rules[2].period");
  }

  @Test
  void aCriterionOfAnotherTypeIsRejectedInsteadOfIgnored() {
    EligibilityRuleDraft relocationWithCountry =
        new EligibilityRuleDraft(
            EligibilityRuleType.RELOCATION_WILLINGNESS,
            null,
            null,
            null,
            "GT",
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null);

    assertThat(violationsOf(List.of(relocationWithCountry)))
        .containsExactly(new FieldViolation("rules[0].type", "FIELD_NOT_FOR_TYPE"));
  }

  @Test
  void invalidCodesAndOutOfRangeValuesAreRejected() {
    EligibilityRuleDraft badCountry =
        new EligibilityRuleDraft(
            EligibilityRuleType.COUNTRY_OF_RESIDENCE,
            null,
            null,
            List.of("GT", "ZZ"),
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null);
    EligibilityRuleDraft tooManyYears =
        new EligibilityRuleDraft(
            EligibilityRuleType.YEARS_OF_EXPERIENCE,
            null,
            null,
            null,
            null,
            null,
            61,
            null,
            null,
            null,
            null,
            null,
            null,
            null);
    EligibilityRuleDraft negativeSalary =
        new EligibilityRuleDraft(
            EligibilityRuleType.SALARY_EXPECTATION,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            new BigDecimal("-1"),
            "XXZ",
            SalaryPeriod.MONTH);

    assertThat(violationsOf(List.of(badCountry, tooManyYears, negativeSalary)))
        .containsExactlyInAnyOrder(
            new FieldViolation("rules[0].countries[1]", "INVALID_COUNTRY"),
            new FieldViolation("rules[1].minYears", "OUT_OF_RANGE"),
            new FieldViolation("rules[2].maxAmount", "OUT_OF_RANGE"),
            new FieldViolation("rules[2].currency", "INVALID_CURRENCY"));
  }

  @Test
  void twoRulesOfTheSameTypeAreDuplicatesButTwoLanguagesAreNot() {
    EligibilityRule english = EligibilityCases.rules().get(6);
    EligibilityRule french = EligibilityCases.rules().get(7);
    EligibilityRule relocation = EligibilityCases.rules().get(8);

    assertThat(
            EligibilityRules.of(
                List.of(EligibilityCases.draftOf(english), EligibilityCases.draftOf(french))))
        .hasSize(2);
    assertThat(
            violationsOf(
                List.of(
                    EligibilityCases.draftOf(relocation), EligibilityCases.draftOf(relocation))))
        .containsExactly(new FieldViolation("rules[1]", "DUPLICATE"));
  }

  @Test
  void hideAndActiveDefaultToBlockingOnlyAndActive() {
    EligibilityRule built =
        EligibilityRules.of(List.of(draft(EligibilityRuleType.RELOCATION_WILLINGNESS))).get(0);

    assertThat(built.hideIfNotEligible()).isFalse();
    assertThat(built.active()).isTrue();
  }

  @Test
  void theSetIsCappedAndANullEntryIsReportedByPosition() {
    List<EligibilityRuleDraft> many =
        Collections.nCopies(
            EligibilityRules.MAX + 1, draft(EligibilityRuleType.RELOCATION_WILLINGNESS));
    List<EligibilityRuleDraft> withNull = new ArrayList<>();
    withNull.add(null);

    assertThatThrownBy(() -> EligibilityRules.of(many))
        .isInstanceOfSatisfying(
            ValidationFailedException.class,
            failure ->
                assertThat(failure.violations())
                    .containsExactly(new FieldViolation("rules", "TOO_MANY")));
    assertThat(violationsOf(withNull))
        .containsExactly(new FieldViolation("rules[0].type", "REQUIRED"));
  }

  @Test
  void theModalitiesAreKeptInTheScaleOrderWithoutRepeats() {
    EligibilityRuleDraft modality =
        new EligibilityRuleDraft(
            EligibilityRuleType.MODALITY,
            null,
            null,
            null,
            null,
            null,
            null,
            List.of(WorkModality.ONSITE, WorkModality.REMOTE, WorkModality.ONSITE),
            null,
            null,
            null,
            null,
            null,
            null);

    assertThat(EligibilityRules.of(List.of(modality)).get(0).modalities())
        .containsExactly(WorkModality.REMOTE, WorkModality.ONSITE);
  }
}
