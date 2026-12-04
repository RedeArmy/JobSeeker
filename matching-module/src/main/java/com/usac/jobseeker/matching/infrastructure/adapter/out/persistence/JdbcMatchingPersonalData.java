package com.usac.jobseeker.matching.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.auth.application.usecase.exportmydata.PersonalDataPort;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Lo que `matching` calculó sobre una persona (REQ-C-05). Solo los puntajes que ella vio o de las
 * vacantes a las que postuló (BR-VIS-01), y cuántas veces apareció en sugerencias sin decir a quién
 * se la mostraron. Los vectores no salen: son números derivados del texto que ya se exporta.
 */
public class JdbcMatchingPersonalData implements PersonalDataPort {

  private static final String SCORES =
      "select coalesce(json_agg(t), '[]'::json)::text from (select s.job_posting_id, s.overall,"
          + " s.completeness, s.calibrated, s.reason, s.breakdown, s.computed_at"
          + " from compatibility_scores_current s join profile_embedding_accounts p"
          + " on p.candidate_profile_id = s.candidate_profile_id where p.account_id = :account"
          + " and s.reason in ('CANDIDATE_VIEW', 'APPLIED') order by s.computed_at) t";

  private static final String SCORE_HISTORY =
      "select coalesce(json_agg(t), '[]'::json)::text from (select s.job_posting_id, s.overall,"
          + " s.completeness, s.reason, s.created_at from compatibility_score_snapshots s"
          + " join profile_embedding_accounts p on p.candidate_profile_id = s.candidate_profile_id"
          + " where p.account_id = :account and s.reason in ('APPLIED', 'STAGE_CHANGED')"
          + " order by s.created_at) t";

  private static final String SHOWN =
      "select coalesce(json_agg(t), '[]'::json)::text from (select to_char(v.viewed_at, 'YYYY-MM')"
          + " as month, count(*) as times from profile_view_log v join profile_embedding_accounts p"
          + " on p.candidate_profile_id = v.candidate_profile_id where p.account_id = :account"
          + " group by 1 order by 1) t";

  private static final String SEEN =
      "select coalesce(json_agg(t), '[]'::json)::text from (select job_posting_id, viewed_at"
          + " from profile_view_log where viewer_account_id = :account order by viewed_at) t";

  // BR-MATCH-11: lo que esta cuenta valoró. La valoración de un reclutador sobre un candidato no
  // se exporta al candidato: es una evaluación interna, como el motivo de un descarte
  // (BR-TRACK-03).
  private static final String FEEDBACK_GIVEN =
      "select coalesce(json_agg(t), '[]'::json)::text from (select job_posting_id, rater_role,"
          + " verdict, reason, overall, algorithm_version, updated_at from match_feedback"
          + " where rater_account_id = :account order by updated_at) t";

  private final JdbcClient jdbc;

  public JdbcMatchingPersonalData(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Map<String, String> sections(AccountId account) {
    Map<String, String> sections = new LinkedHashMap<>();
    sections.put("compatibilityScores", json(SCORES, account));
    sections.put("compatibilityScoreHistory", json(SCORE_HISTORY, account));
    sections.put("shownInSuggestions", json(SHOWN, account));
    sections.put("suggestionsISaw", json(SEEN, account));
    sections.put("matchFeedbackGiven", json(FEEDBACK_GIVEN, account));
    return sections;
  }

  private String json(String sql, AccountId account) {
    return jdbc.sql(sql).param("account", account.value()).query(String.class).single();
  }
}
