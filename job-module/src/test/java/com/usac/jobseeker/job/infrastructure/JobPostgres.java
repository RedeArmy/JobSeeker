package com.usac.jobseeker.job.infrastructure;

import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Un único Postgres 17 con la migración del módulo para todas sus pruebas de infraestructura (mismo
 * criterio que en `auth`: un contenedor por JVM, no por clase). Como `job` depende de `auth`, en el
 * classpath está también la migración real de `accounts` y la clave foránea se prueba contra ella.
 */
public final class JobPostgres {

  // La misma imagen y digest que docker-compose.yml (ADR-0028): con la etiqueta suelta `pg17`,
  // pgvector 1.0 entró sin aviso y cambió el valor por defecto de `hnsw.iterative_scan`.
  private static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer(
          DockerImageName.parse(
                  "pgvector/pgvector:0.8.7-pg17@sha256:b513c48566e4777cd3370451400000c78eda6a08131d68f4c31d4a76f27bd8fd")
              .asCompatibleSubstituteFor("postgres"));
  private static DataSource dataSource;

  private JobPostgres() {}

  public static synchronized DataSource dataSource() {
    if (dataSource == null) {
      POSTGRES.start();
      dataSource =
          new DriverManagerDataSource(
              POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
      // Como en `app` (ADR-0027): las extensiones se crean fuera del módulo.
      try (var connection = dataSource.getConnection();
          var statement = connection.createStatement()) {
        statement.execute("create extension if not exists pg_trgm");
      } catch (java.sql.SQLException failure) {
        throw new IllegalStateException("no se pudo crear la extensión pg_trgm", failure);
      }
      // Como en `app` (ADR-0027, decisión 8): el classpath de este módulo incluye migraciones de
      // `auth` con CREATE INDEX CONCURRENTLY, que con el bloqueo transaccional de Flyway esperan a
      // su propia transacción y no terminan (TD-080).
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
