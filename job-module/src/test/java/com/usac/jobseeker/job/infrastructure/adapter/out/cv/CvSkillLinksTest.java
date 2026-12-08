package com.usac.jobseeker.job.infrastructure.adapter.out.cv;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.cv.application.usecase.resolveskills.SkillLink;
import com.usac.jobseeker.job.application.support.RequirementSkillLink;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CvSkillLinksTest {

  // El enlace de `cv` se traduce al tipo de `job`; lo que `cv` no enlaza no aparece.
  @Test
  void translatesTheLinksThatCvReturns() {
    UUID concept = UUID.randomUUID();
    var adapter =
        new CvSkillLinks(
            query -> {
              assertThat(query.names()).containsExactly("Java", "Cobol");
              return Map.of("Java", new SkillLink(concept, SkillLink.EXACT_LABEL, "v1.2.1"));
            });

    assertThat(adapter.link(List.of("Java", "Cobol")))
        .containsExactly(
            Map.entry("Java", new RequirementSkillLink(concept, "EXACT_LABEL", "v1.2.1")));
  }
}
