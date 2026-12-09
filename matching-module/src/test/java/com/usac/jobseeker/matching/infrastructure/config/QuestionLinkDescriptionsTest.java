package com.usac.jobseeker.matching.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.job.domain.model.ProfileField;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/**
 * El recurso de descripciones describe exactamente los campos que `job` sabe vincular (BR-APPQ-03):
 * un campo nuevo sin descripción nunca se sugeriría, y uno que no existe se ignoraría.
 */
class QuestionLinkDescriptionsTest {

  @Test
  void everyProfileFieldIsDescribedInBothLanguages() {
    var described = QuestionLinkConfiguration.descriptions().byField();

    assertThat(described.keySet())
        .containsExactlyInAnyOrderElementsOf(
            Arrays.stream(ProfileField.values()).map(Enum::name).toList());
    assertThat(described.values()).allSatisfy(texts -> assertThat(texts).hasSizeGreaterThan(1));
  }
}
