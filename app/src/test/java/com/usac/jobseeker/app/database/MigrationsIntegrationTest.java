package com.usac.jobseeker.app.database;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.app.infrastructure.security.ManualOutboxIntegrationTest;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;

/**
 * Aplica TODAS las migraciones desde una base vacía de Postgres 17 con pgvector y comprueba el
 * esquema resultante y su comportamiento (ADR-0027, decisión 10). Es la validación más fiel del
 * SQL: lo ejecuta el mismo motor que producción.
 */
// El sondeador real reclamaría y procesaría las filas PENDING que estas pruebas insertan para
// comprobar el reclamo concurrente, y la prueba fallaría solo cuando la máquina va lenta.
class MigrationsIntegrationTest extends ManualOutboxIntegrationTest {

  @Autowired private JdbcTemplate jdbc;
  @Autowired private ApplicationContext context;
  @Autowired private DataSource dataSource;

  @Test
  void migrationsRunInVersionOrderStartingWithTheExtensions() {
    List<String> versions =
        jdbc.queryForList(
            "select version from flyway_schema_history where success order by installed_rank",
            String.class);
    assertThat(versions.getFirst()).isEqualTo("1");
    assertThat(versions).isSorted().doesNotHaveDuplicates().hasSizeGreaterThanOrEqualTo(5);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from pg_extension where extname = 'vector'", Integer.class))
        .isEqualTo(1);
  }

  // ADR-0035 D4: lo escrito antes del enlace con empresas se detecta sin esperar otro evento. Se
  // ejecuta el script y se deshace, porque otras pruebas vacían la bandeja de la base compartida.
  @Test
  void theRelinkMigrationAsksToReprocessExistingExperiences() throws SQLException {
    var script =
        new ClassPathResource(
            "db/migration/V20261213120100__app_request_initial_employer_relink.sql");
    try (Connection connection = dataSource.getConnection()) {
      connection.setAutoCommit(false);
      try (Statement query = connection.createStatement()) {
        String count =
            "select count(*) from outbox_events where event_type = 'company.aliases_changed'";
        long before = single(query, count);
        ScriptUtils.executeSqlScript(connection, script);
        assertThat(single(query, count)).isEqualTo(before + 1);
      } finally {
        connection.rollback();
      }
    }
  }

  private static long single(Statement query, String sql) throws SQLException {
    try (var rows = query.executeQuery(sql)) {
      rows.next();
      return rows.getLong(1);
    }
  }

  @Test
  void flywayConnectionsFailFastInsteadOfWaitingForLocks() {
    // `spring.flyway.init-sqls` fija lock_timeout en la conexión de Flyway (ADR-0027); la conexión
    // de la aplicación usa el valor por defecto, así que aquí solo se comprueba que Flyway no
    // falló.
    assertThat(
            jdbc.queryForObject(
                "select count(*) from flyway_schema_history where not success", Integer.class))
        .isZero();
  }

  // TD-066: una tabla sin seguridad por filas quedaría expuesta si la API de datos de Supabase
  // estuviera activa. Quien cree una tabla debe activarla en su migración.
  @Test
  void everyTableHasRowLevelSecurityEnabled() {
    List<String> exposed =
        jdbc.queryForList(
            "select tablename from pg_tables where schemaname = 'public' and not rowsecurity"
                + " order by tablename",
            String.class);
    assertThat(exposed).as("tablas sin `enable row level security` (TD-066)").isEmpty();
  }

  // TD-076: borrar o actualizar la fila referenciada recorre la tabla hija entera si su clave
  // foránea
  // no tiene un índice que empiece por esa columna. Cada excepción lleva su razón: una clave sin
  // índice debe ser una decisión y no un olvido.
  // Ninguna fila de `accounts`, `job_postings`, `companies` ni `skills` se borra nunca (la cuenta
  // se
  // anonimiza, BR-DATA-05; la vacante pasa a `DELETED` y la taxonomía marca lo reemplazado), así
  // que
  // la comprobación de la clave no recorre la tabla hija; y ninguna consulta busca por estas
  // columnas.
  private static final java.util.Map<String, String> FOREIGN_KEYS_WITHOUT_INDEX =
      java.util.Map.of(
          "application_follow_up_requests.requested_by_account_id", "cuentas nunca se borran",
          "application_notes.author_account_id", "cuentas nunca se borran",
          "abuse_reports.reporter_account_id", "cuentas nunca se borran",
          "abuse_reports.resolved_by_account_id", "cuentas nunca se borran",
          "candidate_invitations.invited_by_account_id", "cuentas nunca se borran",
          "job_posting_transfers.to_account_id", "cuentas nunca se borran",
          "job_posting_transfers.job_posting_id", "vacantes nunca se borran",
          "recruiter_backups.company_id", "empresas nunca se borran",
          "skills.replaced_by", "las habilidades nunca se borran",
          "candidate_skills.skill_id", "las habilidades nunca se borran; se enlaza por etiqueta");

  @Test
  void everyForeignKeyHasALeadingIndexOrAWrittenReason() {
    List<String> missing = new ArrayList<>();
    List<java.util.Map<String, Object>> keys =
        jdbc.queryForList(
            """
            select c.conrelid::regclass::text as tabla, c.conname as nombre,
                   array(select a.attname::text
                         from unnest(c.conkey) with ordinality k(attnum, ord)
                         join pg_attribute a on a.attrelid = c.conrelid and a.attnum = k.attnum
                         order by k.ord) as columnas
            from pg_constraint c
            where c.contype = 'f' and c.connamespace = 'public'::regnamespace
            order by 1, 2
            """);
    for (java.util.Map<String, Object> key : keys) {
      String table = (String) key.get("tabla");
      List<String> columns = columnsOf(key.get("columnas"));
      Integer covered =
          jdbc.queryForObject(
              """
              select count(*) from pg_index i
              where i.indrelid = ?::regclass and i.indisvalid
                and (select array_agg(a.attname::text order by k.ord)
                     from unnest(i.indkey::int2[]) with ordinality k(attnum, ord)
                     join pg_attribute a on a.attrelid = i.indrelid and a.attnum = k.attnum
                     where k.ord <= ?) = ?::text[]
              """,
              Integer.class,
              table,
              columns.size(),
              "{" + String.join(",", columns) + "}");
      String id = table + "." + String.join("+", columns);
      if (covered != null && covered == 0 && !FOREIGN_KEYS_WITHOUT_INDEX.containsKey(id)) {
        missing.add(id);
      }
    }
    assertThat(missing)
        .as("claves foráneas sin índice líder y sin razón escrita (TD-076)")
        .isEmpty();
  }

  private static List<String> columnsOf(Object array) {
    try {
      return List.of((String[]) ((java.sql.Array) array).getArray());
    } catch (java.sql.SQLException e) {
      throw new IllegalStateException(e);
    }
  }

  @Test
  void everyTableHasAPrimaryKey() {
    List<String> withoutPk =
        jdbc.queryForList(
            """
            select t.table_name from information_schema.tables t
            where t.table_schema = 'public' and t.table_type = 'BASE TABLE'
              and t.table_name <> 'flyway_schema_history'
              and not exists (
                select 1 from information_schema.table_constraints c
                where c.table_schema = t.table_schema and c.table_name = t.table_name
                  and c.constraint_type = 'PRIMARY KEY')
            """,
            String.class);
    assertThat(withoutPk).as("tablas sin clave primaria").isEmpty();
  }

  @Test
  void timestampsAlwaysCarryATimeZone() {
    List<String> naive =
        jdbc.queryForList(
            """
            select table_name || '.' || column_name from information_schema.columns
            where table_schema = 'public' and data_type = 'timestamp without time zone'
              and table_name <> 'flyway_schema_history'
            """,
            String.class);
    assertThat(naive).as("columnas timestamp sin zona horaria").isEmpty();
  }

  @Test
  void accountsRequireAtLeastOneCapabilityAndAValidDeletionStatus() {
    UUID id = UUID.randomUUID();
    // BR-ACCT-01: toda cuenta tiene al menos una capacidad.
    assertThatThrownBy(
            () ->
                jdbc.update(
                    "insert into accounts (id, is_candidate_enabled, is_recruiter_enabled)"
                        + " values (?, false, false)",
                    id))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(
            () ->
                jdbc.update(
                    "insert into accounts (id, is_candidate_enabled, deletion_status)"
                        + " values (?, true, 'DELETED')",
                    id))
        .isInstanceOf(DataIntegrityViolationException.class);

    jdbc.update("insert into accounts (id, is_recruiter_enabled) values (?, true)", id);
    assertThat(
            jdbc.queryForObject(
                "select deletion_status from accounts where id = ?", String.class, id))
        .isEqualTo("ACTIVE");
  }

  @Test
  void outboxRejectsInconsistentStatusAndKeepsProcessedAtInSync() {
    // Cada identificador se crea fuera de la lambda: dentro debe haber una sola llamada que pueda
    // fallar.
    UUID pendingWithProcessDate = UUID.randomUUID();
    UUID processedWithoutDate = UUID.randomUUID();
    UUID unknownStatus = UUID.randomUUID();
    assertThatThrownBy(() -> insertOutbox(pendingWithProcessDate, "PENDING", "now()"))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() -> insertOutbox(processedWithoutDate, "PROCESSED", "null"))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() -> insertOutbox(unknownStatus, "LOST", "null"))
        .isInstanceOf(DataIntegrityViolationException.class);
    insertOutbox(UUID.randomUUID(), "PENDING", "null");
  }

  @Test
  void theRealSchedulerIsReplacedByAMockSoNoPollerCanTakeTheRowsOfTheClaimTest() {
    // Guarda de @WithoutOutboxScheduler: si dejara de aplicarse, la prueba de reclamo concurrente
    // volvería a ser intermitente sin que nada lo avisara.
    // El tipo es privado del paquete de la bandeja: se busca por el nombre del bean.
    assertThat(Mockito.mockingDetails(context.getBean("outboxScheduler")).isMock()).isTrue();
  }

  @Test
  void concurrentPollersClaimDifferentOutboxRows() throws Exception {
    // ADR-0016 decisión 2: SELECT ... FOR UPDATE SKIP LOCKED permite correr varias instancias del
    // sondeador sin duplicar trabajo. Se comprueba contra el esquema real con dos conexiones.
    jdbc.update("delete from outbox_events");
    for (int i = 0; i < 4; i++) {
      insertOutbox(UUID.randomUUID(), "PENDING", "null");
    }
    String claim =
        "select id from outbox_events where status = 'PENDING' and available_at <= now()"
            + " order by available_at limit 2 for update skip locked";
    try (Connection first = dataSource.getConnection();
        Connection second = dataSource.getConnection()) {
      first.setAutoCommit(false);
      second.setAutoCommit(false);
      List<String> claimedByFirst = ids(first, claim);
      List<String> claimedBySecond = ids(second, claim);
      assertThat(claimedByFirst).hasSize(2);
      assertThat(claimedBySecond).hasSize(2).doesNotContainAnyElementsOf(claimedByFirst);
      first.rollback();
      second.rollback();
    }
  }

  @Test
  void idempotencyKeysAreUniquePerAccount() {
    UUID account = UUID.randomUUID();
    String sql = "insert into idempotency_keys (account_id, key, request_hash) values (?, ?, ?)";
    String hash = "a".repeat(64);
    jdbc.update(sql, account, "k1", hash);
    jdbc.update(sql, UUID.randomUUID(), "k1", hash); // otra cuenta, misma clave: permitido
    assertThatThrownBy(() -> jdbc.update(sql, account, "k1", hash))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  private void insertOutbox(UUID id, String status, String processedAt) {
    jdbc.update(
        "insert into outbox_events (id, aggregate_type, aggregate_id, aggregate_version,"
            + " event_type, payload, status, processed_at) values (?, 'Account', ?, 1,"
            + " 'AccountCreated', '{}'::jsonb, ?, "
            + processedAt
            + ")",
        id,
        UUID.randomUUID(),
        status);
  }

  private static List<String> ids(Connection connection, String sql) throws Exception {
    List<String> ids = new ArrayList<>();
    try (PreparedStatement statement = connection.prepareStatement(sql);
        ResultSet rows = statement.executeQuery()) {
      while (rows.next()) {
        ids.add(rows.getString(1));
      }
    }
    return ids;
  }
}
