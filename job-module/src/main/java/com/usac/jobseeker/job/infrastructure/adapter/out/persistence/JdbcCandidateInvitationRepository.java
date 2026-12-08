package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.CandidateInvitationStorePort;
import com.usac.jobseeker.job.domain.model.CandidateInvitation;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Adaptador JDBC de `candidate_invitations` (ADR-0032). Solo cuenta la vigente (BR-ELIG-13); la
 * unicidad de la vigente la garantiza un índice parcial, así que insertar es `on conflict do
 * nothing` y quien pierde la carrera lo sabe por el resultado.
 */
public class JdbcCandidateInvitationRepository implements CandidateInvitationStorePort {

  private static final String COLUMNS =
      "id, job_posting_id, candidate_account_id, candidate_profile_id, invited_by_account_id,"
          + " created_at";
  private static final String SELECT = "select " + COLUMNS;
  private static final String POSTING = "posting";
  private static final String CANDIDATE = "candidate";

  private final JdbcClient jdbc;

  public JdbcCandidateInvitationRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public boolean isInvited(JobPostingId posting, AccountId candidate) {
    return jdbc.sql(
            "select exists (select 1 from candidate_invitations where job_posting_id = :posting"
                + " and candidate_account_id = :candidate and revoked_at is null)")
        .param(POSTING, posting.value())
        .param(CANDIDATE, candidate.value())
        .query(Boolean.class)
        .single();
  }

  @Override
  public Optional<CandidateInvitation> findActive(JobPostingId posting, UUID candidateProfileId) {
    return jdbc.sql(
            SELECT
                + " from candidate_invitations where job_posting_id = :posting"
                + " and candidate_profile_id = :profile and revoked_at is null")
        .param(POSTING, posting.value())
        .param("profile", candidateProfileId)
        .query(JdbcCandidateInvitationRepository::row)
        .optional();
  }

  @Override
  public boolean insert(CandidateInvitation invitation) {
    return jdbc.sql(
                "insert into candidate_invitations ("
                    + COLUMNS
                    + ") values (:id, :posting, :candidate, :profile, :by, :at)"
                    + " on conflict do nothing")
            .param("id", invitation.id())
            .param(POSTING, invitation.posting().value())
            .param(CANDIDATE, invitation.candidate().value())
            .param("profile", invitation.candidateProfileId())
            .param("by", invitation.invitedBy().value())
            .param("at", Timestamp.from(invitation.createdAt()))
            .update()
        == 1;
  }

  @Override
  public boolean revoke(UUID invitationId, Instant at) {
    return jdbc.sql(
                "update candidate_invitations set revoked_at = greatest(:at, created_at)"
                    + " where id = :id and revoked_at is null")
            .param("id", invitationId)
            .param("at", Timestamp.from(at))
            .update()
        == 1;
  }

  @Override
  public List<CandidateInvitation> findActiveByPosting(JobPostingId posting) {
    return jdbc.sql(
            SELECT
                + " from candidate_invitations where job_posting_id = :posting"
                + " and revoked_at is null order by created_at desc, id")
        .param(POSTING, posting.value())
        .query(JdbcCandidateInvitationRepository::row)
        .list();
  }

  @Override
  public List<CandidateInvitation> findActiveByCandidate(AccountId candidate) {
    return jdbc.sql(
            SELECT
                + " from candidate_invitations where candidate_account_id = :candidate"
                + " and revoked_at is null order by created_at desc, id")
        .param(CANDIDATE, candidate.value())
        .query(JdbcCandidateInvitationRepository::row)
        .list();
  }

  @Override
  public Set<AccountId> invitedAmong(JobPostingId posting, Collection<AccountId> candidates) {
    UUID[] ids = candidates.stream().map(AccountId::value).toArray(UUID[]::new);
    return new HashSet<>(
        jdbc.sql(
                "select candidate_account_id from candidate_invitations"
                    + " where job_posting_id = :posting and revoked_at is null"
                    + " and candidate_account_id = any(:candidates)")
            .param(POSTING, posting.value())
            .param("candidates", ids)
            .query((rs, n) -> new AccountId(rs.getObject(1, UUID.class)))
            .list());
  }

  private static CandidateInvitation row(ResultSet rs, int n) throws SQLException {
    return new CandidateInvitation(
        rs.getObject("id", UUID.class),
        new JobPostingId(rs.getObject("job_posting_id", UUID.class)),
        new AccountId(rs.getObject("candidate_account_id", UUID.class)),
        rs.getObject("candidate_profile_id", UUID.class),
        new AccountId(rs.getObject("invited_by_account_id", UUID.class)),
        rs.getTimestamp("created_at").toInstant());
  }
}
