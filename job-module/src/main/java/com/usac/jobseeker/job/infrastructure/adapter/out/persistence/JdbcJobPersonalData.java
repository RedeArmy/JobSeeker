package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.auth.application.usecase.exportmydata.PersonalDataPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Las vacantes de una persona (REQ-C-05), con sus requisitos, y sus traspasos sin decir quién es la
 * otra cuenta.
 */
public class JdbcJobPersonalData implements PersonalDataPort {

  private static final String POSTINGS =
      "select coalesce(json_agg(t), '[]'::json)::text from (select p.id, p.title, p.description,"
          + " p.modality, p.country, p.salary_min, p.salary_max, p.salary_currency,"
          + " p.salary_period, p.status, p.created_at, p.published_at, p.closed_at,"
          + " (select coalesce(json_agg(r order by r.position), '[]'::json) from (select"
          + " requirement_type, is_mandatory, skill_name, min_level, education_level, min_years,"
          + " language, min_proficiency, position from job_requirements"
          + " where job_posting_id = p.id) r) as requirements"
          + " from job_postings p where p.recruiter_account_id = :account order by p.created_at) t";

  private static final String TRANSFERS =
      "select coalesce(json_agg(t), '[]'::json)::text from (select job_posting_id, case when"
          + " from_account_id = :account then 'GIVEN' else 'RECEIVED' end as direction, reason,"
          + " transferred_at, reverted_at from job_posting_transfers"
          + " where from_account_id = :account or to_account_id = :account"
          + " order by transferred_at) t";

  private final JdbcClient jdbc;

  public JdbcJobPersonalData(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Map<String, String> sections(AccountId account) {
    Map<String, String> sections = new LinkedHashMap<>();
    sections.put("jobPostings", json(POSTINGS, account));
    sections.put("jobPostingTransfers", json(TRANSFERS, account));
    return sections;
  }

  private String json(String sql, AccountId account) {
    return jdbc.sql(sql).param("account", account.value()).query(String.class).single();
  }
}
