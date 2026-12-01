package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** El nombre que puso la persona acaba siendo una ruta dentro del ZIP: no puede salirse. */
class CvExportNameTest {

  @Test
  void aDisplayNameCannotLeaveItsFolder() {
    assertThat(JdbcCvPersonalData.safeName("../../etc/passwd")).doesNotContain("/", "..");
    assertThat(JdbcCvPersonalData.safeName("..\\secreto")).doesNotContain("\\", "..");
    assertThat(JdbcCvPersonalData.safeName("Currículum 2026.pdf")).isEqualTo("Currículum 2026.pdf");
    assertThat(JdbcCvPersonalData.safeName("   ")).isEqualTo("archivo");
  }
}
