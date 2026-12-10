package com.usac.jobseeker.app.database;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Cada módulo arranca su propio Postgres de pruebas y migra con Flyway; si uno olvida la
 * configuración que `app` usa en producción (ADR-0027, decisión 8), un `CREATE INDEX CONCURRENTLY`
 * de cualquier módulo cuyo classpath lo incluya espera a la propia transacción de Flyway y la
 * prueba se cuelga horas sin un mensaje (le pasó a `auth`, `cv` y `job` con el índice de TD-080).
 * Esta prueba lo convierte en un fallo inmediato y con nombre.
 */
class FlywayTestHarnessesTest {

  private static final String TRANSACTIONAL_LOCK = "flyway.postgresql.transactional.lock";
  private static final String LOCK_TIMEOUT = "lock_timeout";

  @Test
  void everyModuleHarnessMirrorsTheProductionFlywaySettings() throws IOException {
    Path root = MigrationConventionsTest.repositoryRoot();
    List<String> checked = new ArrayList<>();
    List<String> violations = new ArrayList<>();
    try (Stream<Path> modules = Files.list(root)) {
      for (Path module : modules.sorted().toList()) {
        Path tests = module.resolve("src/test/java");
        if (!Files.isDirectory(tests)) {
          continue;
        }
        try (Stream<Path> files = Files.walk(tests)) {
          for (Path file : files.filter(f -> f.toString().endsWith("Postgres.java")).toList()) {
            String source = Files.readString(file);
            if (source.contains("Flyway.configure()")) {
              checked.add(file.getFileName().toString());
              violations.addAll(violations(file.getFileName().toString(), source));
            }
          }
        }
      }
    }
    assertThat(checked).as("arneses de pruebas encontrados").hasSizeGreaterThanOrEqualTo(5);
    assertThat(violations).isEmpty();
  }

  // Sin las negativas, un comprobador roto dejaría pasar todo en silencio.
  @Test
  void aHarnessMissingEitherSettingIsReported() {
    String ok = "Flyway.configure() \"" + TRANSACTIONAL_LOCK + "\" SET " + LOCK_TIMEOUT;
    assertThat(violations("Ok.java", ok)).isEmpty();
    assertThat(violations("NoLock.java", "Flyway.configure() SET " + LOCK_TIMEOUT))
        .singleElement()
        .asString()
        .contains("NoLock.java", TRANSACTIONAL_LOCK);
    assertThat(violations("NoTimeout.java", "Flyway.configure() \"" + TRANSACTIONAL_LOCK + "\""))
        .singleElement()
        .asString()
        .contains("NoTimeout.java", LOCK_TIMEOUT);
  }

  static List<String> violations(String harness, String source) {
    List<String> found = new ArrayList<>();
    if (!source.contains(TRANSACTIONAL_LOCK)) {
      found.add(
          harness
              + ": falta desactivar `"
              + TRANSACTIONAL_LOCK
              + "` (un índice concurrente "
              + "colgaría la prueba)");
    }
    if (!source.contains(LOCK_TIMEOUT)) {
      found.add(
          harness
              + ": falta `SET "
              + LOCK_TIMEOUT
              + "` (un bloqueo propio debe fallar, no esperar)");
    }
    return found;
  }
}
