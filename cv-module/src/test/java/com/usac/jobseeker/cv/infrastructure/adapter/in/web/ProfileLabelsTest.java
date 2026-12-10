package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.cv.domain.model.EducationLevel;
import com.usac.jobseeker.cv.domain.model.EmploymentTerm;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class ProfileLabelsTest {

  @Test
  void everyLevelHasAReadableLabelThatIsNotItsInternalCode() {
    for (EducationLevel level : EducationLevel.values()) {
      assertThat(ProfileLabels.level(level))
          .isNotBlank()
          .doesNotContain("_")
          .isNotEqualTo(level.name());
    }
  }

  @Test
  void theLabelsAreDistinctSoThePersonCanTellThemApart() {
    assertThat(Arrays.stream(EducationLevel.values()).map(ProfileLabels::level).distinct())
        .hasSize(EducationLevel.values().length);
  }

  // La pantalla recibe el código de la API y el desplegable el valor del catálogo: ambos igual.
  @Test
  void everyTermHasItsOwnLabelFromTheValueAndFromItsCode() {
    assertThat(Arrays.stream(EmploymentTerm.values()).map(ProfileLabels::term))
        .containsExactly("Temporal", "Contrato temporal", "Vacacionista");
    for (EmploymentTerm term : EmploymentTerm.values()) {
      assertThat(ProfileLabels.term(term.name())).isEqualTo(ProfileLabels.term(term));
    }
  }
}
