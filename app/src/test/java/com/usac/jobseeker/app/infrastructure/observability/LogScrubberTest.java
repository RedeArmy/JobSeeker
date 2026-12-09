package com.usac.jobseeker.app.infrastructure.observability;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** TD-069: lo que PostgreSQL y las cabeceras arrastran a un mensaje no llega al registro. */
class LogScrubberTest {

  @Test
  void maskEmailsAnywhereInTheText() {
    assertThat(LogScrubber.scrub("falló para ana.perez+x@correo.example.com ayer"))
        .isEqualTo("falló para [correo] ayer");
  }

  @Test
  void maskTokensAndAuthorizationHeaders() {
    String jwt = "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiIxMjM0NTYifQ.c2lnbmF0dXJl";
    assertThat(LogScrubber.scrub("token " + jwt + " rechazado")).isEqualTo("token [jwt] rechazado");
    assertThat(LogScrubber.scrub("Authorization: Bearer abcdef0123456789xyz"))
        .isEqualTo("Authorization: Bearer [redactado]");
  }

  @Test
  void hideTheValuesPostgresRepeatsInUniqueViolations() {
    String message =
        "org.postgresql.util.PSQLException: ERROR: duplicate key value violates unique constraint"
            + " \"uq_skills_label\"\n  Detail: Key (label)=(Aprendizaje de máquina) already exists.";
    String scrubbed = LogScrubber.scrub(message);
    assertThat(scrubbed)
        .doesNotContain("Aprendizaje de máquina")
        .contains("uq_skills_label")
        .contains("Detail: [omitido]");
  }

  @Test
  void hideValuesInSyntaxAndConversionErrors() {
    assertThat(LogScrubber.scrub("ERROR: invalid input syntax for type integer: \"juan@x.org 55\""))
        .isEqualTo("ERROR: invalid input syntax for type integer: \"[omitido]\"");
    assertThat(LogScrubber.scrub("Failed to convert to type Integer for value 'Ana López'"))
        .isEqualTo("Failed to convert to type Integer for value '[omitido]'");
  }

  @Test
  void leaveOrdinaryMessagesUntouched() {
    String ordinary = "event=outbox_poll_failed Falló una pasada del sondeador de la bandeja";
    assertThat(LogScrubber.scrub(ordinary)).isSameAs(ordinary);
    assertThat(LogScrubber.scrub(null)).isNull();
    assertThat(LogScrubber.scrub("")).isEmpty();
  }
}
