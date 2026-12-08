package com.usac.jobseeker.common.domain.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.ApplicationNotEligibleException.UnmetRule;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** BR-ELIG-02: el rechazo lleva qué reglas se incumplieron y nunca existe sin ninguna. */
class ApplicationNotEligibleExceptionTest {

  @Test
  void itCarriesACopyOfTheUnmetRules() {
    List<UnmetRule> unmet = new ArrayList<>(List.of(new UnmetRule("MODALITY", "NOT_MET")));
    var failure = new ApplicationNotEligibleException(unmet);
    unmet.clear();

    assertThat(failure.unmet()).containsExactly(new UnmetRule("MODALITY", "NOT_MET"));
    assertThat(failure).hasMessageContaining("1 regla");
  }

  @Test
  void itNeedsAtLeastOneRuleAndEveryRuleItsTypeAndReason() {
    List<UnmetRule> none = List.of();
    assertThatThrownBy(() -> new ApplicationNotEligibleException(none))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new UnmetRule(null, "NOT_MET"))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new UnmetRule("MODALITY", null))
        .isInstanceOf(NullPointerException.class);
  }
}
