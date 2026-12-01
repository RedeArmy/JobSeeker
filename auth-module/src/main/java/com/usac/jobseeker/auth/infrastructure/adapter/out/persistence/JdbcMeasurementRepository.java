package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.auth.application.support.SurveyStorePort;
import com.usac.jobseeker.auth.application.usecase.getproductmetrics.MetricsReadPort;
import com.usac.jobseeker.auth.application.usecase.recordactivity.ActivityStorePort;
import com.usac.jobseeker.auth.domain.model.ActivityCategory;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/** La medición de producto en la base (ADR-0032, tdd/product-measurement.md §6). */
public class JdbcMeasurementRepository
    implements ActivityStorePort, SurveyStorePort, MetricsReadPort {

  private static final String ACCOUNT = "account";

  private final JdbcClient jdbc;

  public JdbcMeasurementRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public void record(AccountId account, LocalDate day, ActivityCategory category) {
    jdbc.sql(
            "insert into account_activity (account_id, day, category)"
                + " values (:account, :day, :category) on conflict do nothing")
        .param(ACCOUNT, account.value())
        .param("day", day)
        .param("category", category.name())
        .update();
  }

  @Override
  public Optional<Respondent> respondent(AccountId account) {
    return jdbc.sql(
            "select created_at, is_candidate_enabled, is_recruiter_enabled from accounts"
                + " where id = :account and deletion_status = 'ACTIVE'")
        .param(ACCOUNT, account.value())
        .query(
            (rows, n) ->
                new Respondent(
                    rows.getObject("created_at", OffsetDateTime.class).toInstant(),
                    rows.getBoolean("is_candidate_enabled"),
                    rows.getBoolean("is_recruiter_enabled")))
        .optional();
  }

  @Override
  public Optional<Instant> lastAnswer(AccountId account) {
    return latest(
        "select max(answered_at) from survey_responses where account_id = :account", account);
  }

  @Override
  public Optional<Instant> lastDismissal(AccountId account) {
    return latest(
        "select max(dismissed_at) from survey_dismissals where account_id = :account", account);
  }

  private Optional<Instant> latest(String sql, AccountId account) {
    return jdbc.sql(sql)
        .param(ACCOUNT, account.value())
        .query((rows, n) -> Optional.ofNullable(rows.getObject(1, OffsetDateTime.class)))
        .single()
        .map(OffsetDateTime::toInstant);
  }

  @Override
  public void lock(AccountId account) {
    jdbc.sql("select pg_advisory_xact_lock(hashtextextended(:key, 0))")
        .param("key", "survey:" + account.value())
        .query()
        .singleRow();
  }

  @Override
  public void insert(Response r) {
    jdbc.sql(
            "insert into survey_responses (id, account_id, as_candidate, as_recruiter, sus_answers,"
                + " sus_score, nps_score, answered_at) values (:id, :account, :candidate,"
                + " :recruiter, cast(:answers as smallint[]), :sus, :nps, :at)")
        .param("id", UUID.randomUUID())
        .param(ACCOUNT, r.account().value())
        .param("candidate", r.asCandidate())
        .param("recruiter", r.asRecruiter())
        .param("answers", r.susAnswers().toString().replace('[', '{').replace(']', '}'))
        .param("sus", r.susScore())
        .param("nps", r.npsScore())
        .param("at", r.answeredAt().atOffset(ZoneOffset.UTC))
        .update();
  }

  @Override
  public void dismiss(AccountId account, Instant at) {
    jdbc.sql(
            "insert into survey_dismissals (account_id, dismissed_at) values (:account, :at)"
                + " on conflict (account_id) do update set dismissed_at = excluded.dismissed_at")
        .param(ACCOUNT, account.value())
        .param("at", at.atOffset(ZoneOffset.UTC))
        .update();
  }

  @Override
  public int unlink(AccountId account) {
    jdbc.sql("delete from survey_dismissals where account_id = :account")
        .param(ACCOUNT, account.value())
        .update();
    return jdbc.sql("update survey_responses set account_id = null where account_id = :account")
        .param(ACCOUNT, account.value())
        .update();
  }

  // Los días son UTC en los dos lados: el del registro y el de la actividad.
  @Override
  public List<Cohort> cohort(LocalDate registeredUpTo, int activeFromDay, int activeToDay) {
    return jdbc.sql(
            "select a.id, a.is_candidate_enabled, a.is_recruiter_enabled, exists ("
                + " select 1 from account_activity v where v.account_id = a.id and v.day between"
                + " (a.created_at at time zone 'UTC')::date + cast(:from as int) and"
                + " (a.created_at at time zone 'UTC')::date + cast(:to as int)) as active"
                + " from accounts a where (a.created_at at time zone 'UTC')::date <= :upTo")
        .param("from", activeFromDay)
        .param("to", activeToDay)
        .param("upTo", registeredUpTo)
        .query(
            (rows, n) ->
                new Cohort(
                    new AccountId(rows.getObject("id", UUID.class)),
                    rows.getBoolean("is_candidate_enabled"),
                    rows.getBoolean("is_recruiter_enabled"),
                    rows.getBoolean("active")))
        .list();
  }

  @Override
  public List<Answer> answers() {
    return jdbc.sql(
            "select account_id, as_candidate, as_recruiter, sus_score, nps_score"
                + " from survey_responses")
        .query(
            (rows, n) -> {
              UUID account = rows.getObject("account_id", UUID.class);
              return new Answer(
                  account == null ? null : new AccountId(account),
                  rows.getBoolean("as_candidate"),
                  rows.getBoolean("as_recruiter"),
                  rows.getDouble("sus_score"),
                  rows.getInt("nps_score"));
            })
        .list();
  }
}
