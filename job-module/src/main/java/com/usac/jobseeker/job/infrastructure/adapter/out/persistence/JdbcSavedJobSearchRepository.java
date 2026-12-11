package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.SavedJobSearchStorePort;
import com.usac.jobseeker.job.domain.model.SavedJobSearch;
import com.usac.jobseeker.job.domain.model.SearchAlertFrequency;
import com.usac.jobseeker.job.domain.model.WorkModality;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Adaptador JDBC de las búsquedas guardadas (REQ-C-02, ADR-0032). El alta toma un candado de
 * transacción de la cuenta antes de contar, así dos altas simultáneas no superan el tope.
 */
public class JdbcSavedJobSearchRepository implements SavedJobSearchStorePort {

  private static final String ACCOUNT = "account";
  private static final String SELECT =
      "select id, account_id, query_text, modality, country, only_open, frequency, created_at,"
          + " last_checked_at from saved_job_searches";

  private final JdbcClient jdbc;

  public JdbcSavedJobSearchRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<SavedJobSearch> findByAccount(AccountId account) {
    return jdbc.sql(SELECT + " where account_id = :account order by created_at desc, id")
        .param(ACCOUNT, account.value())
        .query((rows, n) -> searchOf(rows))
        .list();
  }

  @Override
  public boolean insertIfUnderLimit(SavedJobSearch search, int max) {
    // Candado de la cuenta hasta el final de la transacción; el hash acota la llave a un entero.
    jdbc.sql("select pg_advisory_xact_lock(hashtextextended(:key, 0))")
        .param("key", "saved_job_searches:" + search.account().value())
        .query()
        .singleValue();
    Long count =
        jdbc.sql("select count(*) from saved_job_searches where account_id = :account")
            .param(ACCOUNT, search.account().value())
            .query(Long.class)
            .single();
    if (count >= max) {
      return false;
    }
    jdbc.sql(
            "insert into saved_job_searches (id, account_id, query_text, modality, country,"
                + " only_open, frequency, created_at, last_checked_at) values (:id, :account,"
                + " :text, :modality, :country, :onlyOpen, :frequency, :createdAt, :checkedAt)")
        .param("id", search.id())
        .param(ACCOUNT, search.account().value())
        .param("text", search.text())
        .param("modality", search.modality() == null ? null : search.modality().name())
        .param("country", search.country())
        .param("onlyOpen", search.onlyOpen())
        .param("frequency", search.frequency().name())
        .param("createdAt", Timestamp.from(search.createdAt()))
        .param("checkedAt", Timestamp.from(search.lastCheckedAt()))
        .update();
    return true;
  }

  @Override
  public boolean delete(UUID id, AccountId account) {
    return jdbc.sql("delete from saved_job_searches where id = :id and account_id = :account")
            .param("id", id)
            .param(ACCOUNT, account.value())
            .update()
        == 1;
  }

  // El filtro por intervalo se hace en la consulta con la frecuencia de cada fila, así una tanda
  // solo trae lo que de verdad toca revisar; las más atrasadas van primero.
  @Override
  public List<SavedJobSearch> findDue(Instant now, int limit) {
    return jdbc.sql(
            SELECT
                + " where last_checked_at + case frequency when 'DAILY' then interval '1 day'"
                + " else interval '7 days' end <= :now order by last_checked_at, id limit :limit")
        .param("now", Timestamp.from(now))
        .param("limit", limit)
        .query((rows, n) -> searchOf(rows))
        .list();
  }

  @Override
  public void markChecked(UUID id, Instant now) {
    jdbc.sql("update saved_job_searches set last_checked_at = :now where id = :id")
        .param("now", Timestamp.from(now))
        .param("id", id)
        .update();
  }

  @Override
  public int eraseOf(AccountId account) {
    return jdbc.sql("delete from saved_job_searches where account_id = :account")
        .param(ACCOUNT, account.value())
        .update();
  }

  private static SavedJobSearch searchOf(java.sql.ResultSet rows) throws java.sql.SQLException {
    String modality = rows.getString("modality");
    return new SavedJobSearch(
        rows.getObject("id", UUID.class),
        new AccountId(rows.getObject("account_id", UUID.class)),
        rows.getString("query_text"),
        modality == null ? null : WorkModality.valueOf(modality),
        rows.getString("country"),
        rows.getBoolean("only_open"),
        SearchAlertFrequency.valueOf(rows.getString("frequency")),
        rows.getTimestamp("created_at").toInstant(),
        rows.getTimestamp("last_checked_at").toInstant());
  }
}
