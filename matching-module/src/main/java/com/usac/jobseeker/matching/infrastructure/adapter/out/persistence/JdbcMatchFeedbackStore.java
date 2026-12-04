package com.usac.jobseeker.matching.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.matching.application.usecase.recordmatchfeedback.MatchFeedbackStorePort;
import com.usac.jobseeker.matching.domain.model.CandidateProfileId;
import com.usac.jobseeker.matching.domain.model.JobPostingId;
import com.usac.jobseeker.matching.domain.model.MatchFeedback;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/** `match_feedback` (ADR-0032, BR-MATCH-11). Una fila por par y lado: la última gana. */
public class JdbcMatchFeedbackStore implements MatchFeedbackStorePort {

  private final JdbcClient jdbc;

  public JdbcMatchFeedbackStore(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  // Un solo `upsert`: conserva cuándo se valoró por primera vez y deja la última opinión.
  @Override
  public void save(MatchFeedback f) {
    jdbc.sql(
            "insert into match_feedback (candidate_profile_id, job_posting_id, rater_role,"
                + " rater_account_id, verdict, reason, overall, calibrated, algorithm_version,"
                + " created_at, updated_at) values (:profile, :job, :role, :rater, :verdict,"
                + " :reason, :overall, :calibrated, :version, :at, :at)"
                + " on conflict (candidate_profile_id, job_posting_id, rater_role) do update set"
                + " rater_account_id = excluded.rater_account_id, verdict = excluded.verdict,"
                + " reason = excluded.reason, overall = excluded.overall,"
                + " calibrated = excluded.calibrated,"
                + " algorithm_version = excluded.algorithm_version,"
                + " updated_at = excluded.updated_at")
        .param("profile", f.profile().value())
        .param("job", f.job().value())
        .param("role", f.role().name())
        .param("rater", f.rater().value())
        .param("verdict", f.verdict().name())
        .param("reason", f.reason() == null ? null : f.reason().name())
        .param("overall", BigDecimal.valueOf(f.overall()).setScale(2, RoundingMode.HALF_UP))
        .param("calibrated", f.calibrated())
        .param("version", f.algorithmVersion())
        .param("at", OffsetDateTime.ofInstant(f.at(), ZoneOffset.UTC))
        .update();
  }

  @Override
  public List<MatchFeedback> latest(int limit) {
    return jdbc.sql(
            "select candidate_profile_id, job_posting_id, rater_role, rater_account_id, verdict,"
                + " reason, overall, calibrated, algorithm_version, updated_at from match_feedback"
                + " order by updated_at desc, candidate_profile_id limit :limit")
        .param("limit", limit)
        .query(
            (rows, n) -> {
              String reason = rows.getString("reason");
              return new MatchFeedback(
                  new CandidateProfileId(rows.getObject("candidate_profile_id", UUID.class)),
                  new JobPostingId(rows.getObject("job_posting_id", UUID.class)),
                  MatchFeedback.Role.valueOf(rows.getString("rater_role")),
                  new AccountId(rows.getObject("rater_account_id", UUID.class)),
                  MatchFeedback.Verdict.valueOf(rows.getString("verdict")),
                  reason == null ? null : MatchFeedback.Reason.valueOf(reason),
                  rows.getBigDecimal("overall").doubleValue(),
                  rows.getBoolean("calibrated"),
                  rows.getString("algorithm_version"),
                  rows.getObject("updated_at", OffsetDateTime.class).toInstant());
            })
        .list();
  }

  @Override
  public Optional<CandidateProfileId> profileOf(AccountId account) {
    return jdbc.sql(
            "select candidate_profile_id from profile_embedding_accounts"
                + " where account_id = :account and anonymized_at is null"
                + " and candidate_profile_id is not null")
        .param("account", account.value())
        .query((rows, n) -> new CandidateProfileId(rows.getObject(1, UUID.class)))
        .optional();
  }
}
