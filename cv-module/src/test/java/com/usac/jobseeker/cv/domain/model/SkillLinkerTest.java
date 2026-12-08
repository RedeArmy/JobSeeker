package com.usac.jobseeker.cv.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** El escalón 1 del ADR-0019: solo enlaza lo que no admite duda. */
class SkillLinkerTest {

  private final UUID java = UUID.randomUUID();

  @Test
  void aKeyOfASingleConceptLinksToIt() {
    assertThat(SkillLinker.link(Set.of(java), false)).contains(java);
  }

  // Control D4: una etiqueta ambigua nunca se enlaza sola.
  @Test
  void aKeySharedByTwoConceptsNeverLinks() {
    assertThat(SkillLinker.link(Set.of(java, UUID.randomUUID()), false)).isEmpty();
  }

  @Test
  void aBlockedOrUnknownKeyNeverLinks() {
    assertThat(SkillLinker.link(Set.of(java), true)).isEmpty();
    assertThat(SkillLinker.link(Set.of(), false)).isEmpty();
  }

  @Test
  void onlyHiddenLabelsCannotLink() {
    assertThat(SkillLabelKind.HIDDEN.links()).isFalse();
    assertThat(SkillLabelKind.PREFERRED.links()).isTrue();
    assertThat(SkillLabelKind.ALTERNATIVE.links()).isTrue();
    assertThat(SkillLabelKind.LOCAL.links()).isTrue();
  }
}
