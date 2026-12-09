package com.usac.jobseeker.app.infrastructure.observability;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.app.InfrastructureTestConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;

/**
 * TD-069 de punta a punta: con el formato JSON real de la consola, un error de base de datos con un
 * valor identificable no deja ese valor en el registro, pero sí el evento y la clase de la
 * excepción.
 */
@SpringBootTest
@Import(InfrastructureTestConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class LogScrubbingIntegrationTest {

  private static final Logger LOG = LoggerFactory.getLogger(LogScrubbingIntegrationTest.class);

  @Test
  void aDatabaseErrorDoesNotLeakTheRejectedValue(CapturedOutput output) {
    Exception failure =
        new IllegalStateException(
            "ERROR: duplicate key value violates unique constraint \"uq_x\"\n"
                + "  Detail: Key (email)=(secreto.unico@correo.example.com) already exists.");

    LOG.error(
        "event=scrub_probe Probar el enmascarado de {}", "carlos@correo.example.com", failure);

    assertThat(output.getAll())
        .contains("event=scrub_probe")
        .contains("IllegalStateException")
        .contains("uq_x")
        .doesNotContain("secreto.unico")
        .doesNotContain("carlos@correo");
  }
}
