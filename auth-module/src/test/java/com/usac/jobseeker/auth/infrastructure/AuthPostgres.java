package com.usac.jobseeker.auth.infrastructure;

import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Un único Postgres 17 con la migración del módulo para todas sus pruebas de infraestructura.
 *
 * <p>Arrancar un contenedor por clase de prueba costaría unos diez segundos cada vez; se levanta
 * una sola vez por JVM y Testcontainers lo retira al terminar. Cada prueba usa identificadores
 * nuevos, así que compartir la base no las acopla.
 */
public final class AuthPostgres {

  // La misma imagen y digest que docker-compose.yml (ADR-0028): con la etiqueta suelta `pg17`,
  // pgvector 1.0 entró sin aviso y cambió el valor por defecto de `hnsw.iterative_scan`.
  private static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer(
          DockerImageName.parse(
                  "pgvector/pgvector:0.8.7-pg17@sha256:b513c48566e4777cd3370451400000c78eda6a08131d68f4c31d4a76f27bd8fd")
              .asCompatibleSubstituteFor("postgres"));
  private static DataSource dataSource;

  private AuthPostgres() {}

  public static synchronized DataSource dataSource() {
    if (dataSource == null) {
      POSTGRES.start();
      dataSource =
          new DriverManagerDataSource(
              POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
      // Solo se migra lo de este módulo: en su classpath únicamente está su propia carpeta.
      // Como en `app` (ADR-0027, decisión 8): con el bloqueo transaccional de Flyway, un
      // CREATE INDEX CONCURRENTLY (TD-080) espera a la propia transacción de Flyway y no termina.
      Flyway.configure()
          .configuration(java.util.Map.of("flyway.postgresql.transactional.lock", "false"))
          // Como en producción (ADR-0027): un bloqueo que no llega falla en segundos en vez de
          // colgar la prueba horas.
          .initSql("SET lock_timeout = '30s'")
          .dataSource(dataSource)
          .locations("classpath:db/migration")
          .load()
          .migrate();
    }
    return dataSource;
  }
}
