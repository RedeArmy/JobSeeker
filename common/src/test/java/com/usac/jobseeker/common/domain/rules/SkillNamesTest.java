package com.usac.jobseeker.common.domain.rules;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** La clave de habilidad que comparten el enlace a la taxonomía y el puntaje (ADR-0019). */
class SkillNamesTest {

  @Test
  void caseAccentsSpacesAndPunctuationDoNotMatter() {
    assertThat(SkillNames.key("Node.js")).isEqualTo("nodejs");
    assertThat(SkillNames.key(" node js ")).isEqualTo("nodejs");
    assertThat(SkillNames.key("Gestión de Proyectos")).isEqualTo("gestiondeproyectos");
  }

  @Test
  void plusAndSharpKeepTheirMeaning() {
    assertThat(SkillNames.key("C++")).isEqualTo("c++");
    assertThat(SkillNames.key("C#")).isEqualTo("c#");
    assertThat(SkillNames.key("C")).isEqualTo("c");
  }

  @Test
  void nothingUsefulIsAnEmptyKey() {
    assertThat(SkillNames.key(null)).isEmpty();
    assertThat(SkillNames.key(" .-/ ")).isEmpty();
  }
}
