package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.auth.application.usecase.exportmydata.PersonalDataPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Lo que `auth` guarda de una persona (REQ-C-05). La base arma el JSON de cada consulta; el SQL es
 * constante (ADR-0032). Del respaldo solo sale su papel y su estado, no quién es la otra persona.
 */
public class JdbcAuthPersonalData implements PersonalDataPort {

  private static final Map<String, String> QUERIES = buildQueries();

  private final JdbcClient jdbc;

  public JdbcAuthPersonalData(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  private static Map<String, String> buildQueries() {
    Map<String, String> q = new LinkedHashMap<>();
    q.put(
        "account",
        "select coalesce(json_agg(t), '[]'::json)::text from (select id, is_candidate_enabled,"
            + " is_recruiter_enabled, recruiter_verification, recruiter_requested_at,"
            + " deletion_status, deletion_requested_at, scheduled_anonymization_at, created_at"
            + " from accounts where id = :account) t");
    // Lo que la persona denunció; nunca la decisión del operador ni sus notas (REQ-P-05).
    q.put(
        "abuseReportsMade",
        "select coalesce(json_agg(t), '[]'::json)::text from (select target_kind, reason, note,"
            + " status, created_at from abuse_reports where reporter_account_id = :account"
            + " order by created_at) t");
    q.put(
        "legalAcceptances",
        "select coalesce(json_agg(t), '[]'::json)::text from (select document, version, accepted_at"
            + " from legal_acceptances where account_id = :account order by accepted_at) t");
    q.put(
        "companyMemberships",
        "select coalesce(json_agg(t), '[]'::json)::text from (select m.requested_name, c.name as"
            + " company, m.status, m.requested_at, m.decided_at, m.ended_at from"
            + " company_memberships m left join companies c on c.id = m.company_id"
            + " where m.account_id = :account order by m.requested_at) t");
    q.put(
        "backups",
        "select coalesce(json_agg(t), '[]'::json)::text from (select case when owner_account_id ="
            + " :account then 'OWNER' else 'BACKUP' end as role, status, created_at, accepted_at"
            + " from recruiter_backups where owner_account_id = :account"
            + " or backup_account_id = :account order by created_at) t");
    // Cómo y cuándo se verificó la cuenta, y los avales que dio o recibió; los nombres de las otras
    // cuentas no salen: solo el rol y el estado (BR-DATA-01).
    q.put(
        "recruiterVerification",
        "select coalesce(json_agg(t), '[]'::json)::text from (select kind, method, needs_review,"
            + " verified_at from recruiter_verifications where account_id = :account) t");
    q.put(
        "recruiterEndorsements",
        "select coalesce(json_agg(t), '[]'::json)::text from (select case when"
            + " endorser_account_id = :account then 'ENDORSER' else 'ENDORSED' end as role, status,"
            + " created_at, revoked_at from recruiter_endorsements where endorser_account_id ="
            + " :account or endorsed_account_id = :account order by created_at) t");
    q.put(
        "notices",
        "select coalesce(json_agg(t), '[]'::json)::text from (select notice_type, created_at,"
            + " read_at from account_notices where account_id = :account order by created_at) t");
    q.put(
        "contact",
        "select coalesce(json_agg(t), '[]'::json)::text from (select email, email_verified,"
            + " updated_at from account_contacts where account_id = :account) t");
    q.put(
        "notificationPreferences",
        "select coalesce(json_agg(t), '[]'::json)::text from (select category, enabled,"
            + " updated_at from notification_preferences where account_id = :account"
            + " order by category) t");
    q.put(
        "notificationDeliveries",
        "select coalesce(json_agg(t), '[]'::json)::text from (select d.channel, d.status,"
            + " d.reason, d.created_at from notification_deliveries d join account_notices n"
            + " on n.id = d.notice_id where n.account_id = :account order by d.created_at) t");
    q.put(
        "activity",
        "select coalesce(json_agg(t), '[]'::json)::text from (select day, category from"
            + " account_activity where account_id = :account order by day, category) t");
    q.put(
        "surveyResponses",
        "select coalesce(json_agg(t), '[]'::json)::text from (select sus_answers, sus_score,"
            + " nps_score, answered_at from survey_responses where account_id = :account"
            + " order by answered_at) t");
    q.put(
        "surveyDismissals",
        "select coalesce(json_agg(t), '[]'::json)::text from (select dismissed_at from"
            + " survey_dismissals where account_id = :account) t");
    return q;
  }

  @Override
  public Map<String, String> sections(AccountId account) {
    Map<String, String> sections = new LinkedHashMap<>();
    QUERIES.forEach(
        (name, sql) ->
            sections.put(
                name,
                jdbc.sql(sql).param("account", account.value()).query(String.class).single()));
    return sections;
  }
}
