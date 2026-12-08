package com.usac.jobseeker.app;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Postgres 17 con pgvector (ADR-0028): la misma versión mayor que Supabase ofrece en producción.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestConfiguration {

  @Bean
  @ServiceConnection
  PostgreSQLContainer postgres() {
    // La misma imagen y digest que docker-compose.yml (ADR-0028): con la etiqueta suelta `pg17`,
    // pgvector 1.0 entró sin aviso y cambió el valor por defecto de `hnsw.iterative_scan`.
    return new PostgreSQLContainer(
        DockerImageName.parse(
                "pgvector/pgvector:0.8.7-pg17@sha256:b513c48566e4777cd3370451400000c78eda6a08131d68f4c31d4a76f27bd8fd")
            .asCompatibleSubstituteFor("postgres"));
  }
}
