package com.usac.jobseeker.matching.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.matching.domain.model.CandidateProfileId;
import com.usac.jobseeker.matching.domain.model.JobPostingId;
import com.usac.jobseeker.matching.domain.model.MatchFeedback;
import com.usac.jobseeker.matching.infrastructure.MatchingPostgres;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Las valoraciones contra Postgres real: una por par y lado, la última gana (BR-MATCH-11). */
class JdbcMatchFeedbackStoreTest {

  private static final Instant T0 = Instant.parse("2026-12-03T10:00:00Z");

  private final JdbcClient jdbc = JdbcClient.create(MatchingPostgres.dataSource());
  private final JdbcMatchFeedbackStore store = new JdbcMatchFeedbackStore(jdbc);
  private final CandidateProfileId profile = new CandidateProfileId(UUID.randomUUID());
  private final JobPostingId job = new JobPostingId(UUID.randomUUID());
  private final AccountId recruiter = new AccountId(UUID.randomUUID());

  private MatchFeedback rating(
      MatchFeedback.Role role,
      MatchFeedback.Verdict verdict,
      MatchFeedback.Reason reason,
      Instant at) {
    return new MatchFeedback(
        profile, job, role, recruiter, verdict, reason, 71.456, false, "v1", at);
  }

  private long rows() {
    return jdbc.sql("select count(*) from match_feedback where candidate_profile_id = :p")
        .param("p", profile.value())
        .query(Long.class)
        .single();
  }

  @Test
  void eachSideKeepsItsLatestRatingWithTheScoreRounded() {
    store.save(rating(MatchFeedback.Role.RECRUITER, MatchFeedback.Verdict.USEFUL, null, T0));
    store.save(
        rating(
            MatchFeedback.Role.RECRUITER,
            MatchFeedback.Verdict.NOT_USEFUL,
            MatchFeedback.Reason.SKILLS,
            T0.plusSeconds(60)));
    store.save(rating(MatchFeedback.Role.CANDIDATE, MatchFeedback.Verdict.USEFUL, null, T0));

    assertThat(rows()).isEqualTo(2);
    MatchFeedback latest =
        store.latest(500).stream()
            .filter(f -> f.profile().equals(profile) && f.role() == MatchFeedback.Role.RECRUITER)
            .findFirst()
            .orElseThrow();
    assertThat(latest.verdict()).isEqualTo(MatchFeedback.Verdict.NOT_USEFUL);
    assertThat(latest.reason()).isEqualTo(MatchFeedback.Reason.SKILLS);
    assertThat(latest.overall()).isEqualTo(71.46);
    assertThat(latest.at()).isEqualTo(T0.plusSeconds(60));
  }

  // La base también exige el motivo de un «no útil»: un adaptador futuro no puede saltarse la
  // regla.
  @Test
  void theDatabaseRejectsANegativeWithoutReason() {
    var insert =
        jdbc.sql(
                "insert into match_feedback (candidate_profile_id, job_posting_id, rater_role,"
                    + " rater_account_id, verdict, overall, calibrated, algorithm_version,"
                    + " created_at, updated_at) values (:p, :j, 'RECRUITER', :r, 'NOT_USEFUL',"
                    + " 50, false, 'v1', now(), now())")
            .param("p", profile.value())
            .param("j", job.value())
            .param("r", recruiter.value());

    assertThatThrownBy(insert::update).isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void theProfileOfAnAccountIsKnownUnlessAnonymized() {
    AccountId ana = new AccountId(UUID.randomUUID());
    jdbc.sql(
            "insert into profile_embedding_accounts (account_id, candidate_profile_id)"
                + " values (:a, :p)")
        .param("a", ana.value())
        .param("p", profile.value())
        .update();

    assertThat(store.profileOf(ana)).contains(profile);
    jdbc.sql("update profile_embedding_accounts set anonymized_at = now() where account_id = :a")
        .param("a", ana.value())
        .update();
    assertThat(store.profileOf(ana)).isEmpty();
    assertThat(store.profileOf(new AccountId(UUID.randomUUID()))).isEmpty();
  }
}
