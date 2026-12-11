package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.auth.application.usecase.exportmydata.PersonalDataPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Las vacantes de una persona (REQ-C-05), con sus requisitos y reglas de elegibilidad, sus
 * invitaciones directas y sus traspasos sin decir quién es la otra cuenta.
 */
public class JdbcJobPersonalData implements PersonalDataPort {

  private static final String POSTINGS =
      "select coalesce(json_agg(t), '[]'::json)::text from (select p.id, p.title, p.description,"
          + " p.modality, p.country, p.salary_min, p.salary_max, p.salary_currency,"
          + " p.salary_period, p.status, p.created_at, p.published_at, p.closed_at,"
          + " (select coalesce(json_agg(r order by r.position), '[]'::json) from (select"
          + " requirement_type, is_mandatory, skill_name, min_level, education_level, min_years,"
          + " language, min_proficiency, position from job_requirements"
          + " where job_posting_id = p.id) r) as requirements,"
          + " (select coalesce(json_agg(e order by e.position), '[]'::json) from (select"
          + " rule_type, criteria, hide_if_not_eligible, active, position from eligibility_rules"
          + " where job_posting_id = p.id) e) as eligibility_rules,"
          + " (select coalesce(json_agg(q order by q.position), '[]'::json) from (select"
          + " question_type, prompt, required, options, profile_field, field_parameter,"
          + " mapping_source, position from application_questions"
          + " where job_posting_id = p.id) q) as application_questions"
          + " from job_postings p where p.recruiter_account_id = :account order by p.created_at) t";

  // Lo que la persona guardó para recibir alertas (REQ-C-02).
  private static final String SAVED_SEARCHES =
      "select coalesce(json_agg(t), '[]'::json)::text from (select query_text, modality, country,"
          + " only_open, frequency, created_at, last_checked_at from saved_job_searches"
          + " where account_id = :account order by created_at) t";

  private static final String TRANSFERS =
      "select coalesce(json_agg(t), '[]'::json)::text from (select job_posting_id, case when"
          + " from_account_id = :account then 'GIVEN' else 'RECEIVED' end as direction, reason,"
          + " transferred_at, reverted_at from job_posting_transfers"
          + " where from_account_id = :account or to_account_id = :account"
          + " order by transferred_at) t";

  // Las invitaciones directas (BR-ELIG-09): recibidas o dadas, sin decir quién es la otra cuenta.
  private static final String INVITATIONS =
      "select coalesce(json_agg(t), '[]'::json)::text from (select job_posting_id, case when"
          + " candidate_account_id = :account then 'RECEIVED' else 'GIVEN' end as direction,"
          + " created_at, revoked_at from candidate_invitations"
          + " where candidate_account_id = :account or invited_by_account_id = :account"
          + " order by created_at) t";

  // Las preguntas que guardó la cuenta (BR-APPQ-12): las personales y las que dejó en una empresa.
  private static final String SAVED_QUESTIONS =
      "select coalesce(json_agg(t), '[]'::json)::text from (select id, company_id is not null as"
          + " in_company, question_type, prompt, required, options, profile_field,"
          + " field_parameter, created_at, updated_at from saved_questions"
          + " where owner_account_id = :account order by created_at, id) t";

  private final JdbcClient jdbc;

  public JdbcJobPersonalData(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Map<String, String> sections(AccountId account) {
    Map<String, String> sections = new LinkedHashMap<>();
    sections.put("jobPostings", json(POSTINGS, account));
    sections.put("jobPostingTransfers", json(TRANSFERS, account));
    sections.put("eligibilityInvitations", json(INVITATIONS, account));
    sections.put("savedQuestions", json(SAVED_QUESTIONS, account));
    sections.put("savedSearches", json(SAVED_SEARCHES, account));
    return sections;
  }

  private String json(String sql, AccountId account) {
    return jdbc.sql(sql).param("account", account.value()).query(String.class).single();
  }
}
