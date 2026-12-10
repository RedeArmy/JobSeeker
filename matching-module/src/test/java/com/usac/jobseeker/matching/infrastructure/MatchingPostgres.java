package com.usac.jobseeker.matching.infrastructure;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Un único Postgres 17 con pgvector y la migración del módulo para todas sus pruebas de
 * infraestructura (un contenedor por JVM, no por clase). La extensión `vector` la crea en
 * producción la V1 de `app`, que no está en el classpath de este módulo, así que aquí se crea antes
 * de migrar.
 */
public final class MatchingPostgres {

  // La misma imagen y digest que docker-compose.yml (ADR-0028): con la etiqueta suelta `pg17`,
  // pgvector 1.0 entró sin aviso y cambió el valor por defecto de `hnsw.iterative_scan`.
  private static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer(
          DockerImageName.parse(
                  "pgvector/pgvector:0.8.7-pg17@sha256:b513c48566e4777cd3370451400000c78eda6a08131d68f4c31d4a76f27bd8fd")
              .asCompatibleSubstituteFor("postgres"));
  private static DataSource dataSource;

  private MatchingPostgres() {}

  public static synchronized DataSource dataSource() {
    if (dataSource == null) {
      POSTGRES.start();
      dataSource =
          new DriverManagerDataSource(
              POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
      try (Connection connection = dataSource.getConnection();
          Statement statement = connection.createStatement()) {
        statement.execute("create extension if not exists vector");
      } catch (SQLException failure) {
        throw new IllegalStateException("no se pudo crear la extensión vector", failure);
      }
      // Como en `app` (ADR-0027, decisión 8): con el bloqueo transaccional de Flyway, un
      // CREATE INDEX CONCURRENTLY espera a la propia transacción de Flyway y no termina nunca.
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

  /** Transacciones sobre la misma base, para los adaptadores que abren la suya (TD-062). */
  public static TransactionTemplate transactions() {
    return new TransactionTemplate(new DataSourceTransactionManager(dataSource()));
  }
}
