package com.usac.jobseeker.app.database;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * TD-066: reproduce lo que un proyecto de Supabase trae de fábrica (los roles `anon` y
 * `authenticated` con permisos por defecto sobre lo que se cree) y comprueba que, tras todas las
 * migraciones, ninguno de los dos puede leer ni escribir nada, ni en las tablas de hoy ni en las de
 * mañana. Sin esto la migración solo se ejercitaría en una base sin esos roles y la rama que revoca
 * nunca correría en el CI.
 */
class SupabaseRolesMigrationTest {

  private static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer(
          DockerImageName.parse(
                  "pgvector/pgvector:0.8.7-pg17@sha256:b513c48566e4777cd3370451400000c78eda6a08131d68f4c31d4a76f27bd8fd")
              .asCompatibleSubstituteFor("postgres"));

  @BeforeAll
  static void start() throws SQLException {
    POSTGRES.start();
    try (Connection c = connection();
        Statement s = c.createStatement()) {
      // Lo que Supabase configura para el rol dueño: todo lo que se cree se concede a los dos
      // roles.
      s.execute("create role anon nologin");
      s.execute("create role authenticated nologin");
      s.execute("grant usage on schema public to anon, authenticated");
      s.execute(
          "alter default privileges in schema public grant all on tables to anon, authenticated");
      s.execute(
          "alter default privileges in schema public grant all on sequences to anon, authenticated");
    }
    Flyway.configure()
        .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
        // Como en la aplicación (ADR-0027, decisión 8): con el bloqueo transaccional por defecto,
        // CREATE INDEX CONCURRENTLY espera a la propia transacción de Flyway y no termina nunca.
        .configuration(java.util.Map.of("flyway.postgresql.transactional.lock", "false"))
        .load()
        .migrate();
  }

  @AfterAll
  static void stop() {
    POSTGRES.stop();
  }

  @Test
  void neitherPublicRoleHasAnyPrivilegeOnAnyExistingTable() throws SQLException {
    assertThat(tablesWithPrivilegeFor("anon")).as("tablas visibles para anon").isEmpty();
    assertThat(tablesWithPrivilegeFor("authenticated"))
        .as("tablas visibles para authenticated")
        .isEmpty();
  }

  @Test
  void aTableCreatedLaterDoesNotInheritPrivilegesEither() throws SQLException {
    try (Connection c = connection();
        Statement s = c.createStatement()) {
      s.execute("create table tabla_posterior (id uuid primary key)");
    }
    assertThat(tablesWithPrivilegeFor("anon")).as("tablas visibles para anon").isEmpty();
  }

  // `has_table_privilege` con varios permisos responde que sí si tiene cualquiera de ellos.
  private static List<String> tablesWithPrivilegeFor(String role) throws SQLException {
    List<String> tables = new ArrayList<>();
    try (Connection c = connection();
        Statement s = c.createStatement();
        ResultSet rs =
            s.executeQuery(
                "select tablename from pg_tables where schemaname = 'public' order by tablename")) {
      while (rs.next()) {
        String table = rs.getString(1);
        try (Statement check = c.createStatement();
            ResultSet r =
                check.executeQuery(
                    "select has_table_privilege('"
                        + role
                        + "', 'public.\""
                        + table
                        + "\"', 'select,insert,update,delete')")) {
          r.next();
          if (r.getBoolean(1)) {
            tables.add(table);
          }
        }
      }
    }
    return tables;
  }

  private static Connection connection() throws SQLException {
    return DriverManager.getConnection(
        POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
  }
}
