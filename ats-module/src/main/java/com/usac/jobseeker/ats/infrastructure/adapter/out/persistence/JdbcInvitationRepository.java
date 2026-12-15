package com.usac.jobseeker.ats.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.ats.application.support.InvitationStorePort;
import com.usac.jobseeker.ats.application.usecase.requestcandidatecontact.ContactLedgerPort;
import com.usac.jobseeker.ats.domain.model.RecontactInvitation;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Adaptador JDBC de `recontact_invitations` (ADR-0032). */
public class JdbcInvitationRepository implements InvitationStorePort, ContactLedgerPort {

  private static final String ID = "id";
  private static final String CANDIDATE = "candidate";
  private static final String JOB = "job";
  private static final String SELECT =
      "select id, recruiter_account_id, candidate_account_id, job_posting_id, status, created_at,"
          + " origin"
          + " from recontact_invitations";

  private final JdbcClient jdbc;

  public JdbcInvitationRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void lock(AccountId recruiter) {
    jdbc.sql("select pg_advisory_xact_lock(hashtextextended(:key, 0))")
        .param("key", "contact-quota:" + recruiter.value())
        .query()
        .singleRow();
  }

  @Override
  public Sent since(AccountId recruiter, Instant from) {
    return jdbc.sql(
            "select count(*) as total, count(*) filter (where to_unavailable) as unavailable"
                + " from recontact_invitations where recruiter_account_id = :recruiter"
                + " and origin = 'SUGGESTION' and created_at > :from")
        .param("recruiter", recruiter.value())
        .param("from", utc(from))
        .query((rs, row) -> new Sent(rs.getInt("total"), rs.getInt("unavailable")))
        .single();
  }

  @Override
  public void markToUnavailable(UUID invitationId) {
    jdbc.sql("update recontact_invitations set to_unavailable = true where id = :id")
        .param(ID, invitationId)
        .update();
  }

  @Override
  public List<AccountId> applicantsOf(Collection<UUID> jobPostingIds, int limit) {
    if (jobPostingIds.isEmpty()) {
      return List.of();
    }
    return jdbc.sql(
            "select distinct candidate_account_id from applications"
                + " where job_posting_id = any(:jobs) order by candidate_account_id limit :limit")
        .param("jobs", jobPostingIds.toArray(UUID[]::new))
        .param("limit", limit)
        .query((rows, n) -> new AccountId(rows.getObject("candidate_account_id", UUID.class)))
        .list();
  }

  @Override
  public boolean alreadyInProcess(AccountId candidate, UUID jobPostingId) {
    return jdbc.sql(
            "select exists (select 1 from applications where candidate_account_id = :candidate"
                + " and job_posting_id = :job) or exists (select 1 from recontact_invitations"
                + " where candidate_account_id = :candidate and job_posting_id = :job)")
        .param(CANDIDATE, candidate.value())
        .param(JOB, jobPostingId)
        .query(Boolean.class)
        .single();
  }

  @Override
  public boolean insert(RecontactInvitation invitation) {
    return jdbc.sql(
                "insert into recontact_invitations (id, recruiter_account_id,"
                    + " candidate_account_id, job_posting_id, status, created_at, origin) values"
                    + " (:id, :recruiter, :candidate, :job, 'PENDING', :at, :origin)"
                    + " on conflict (candidate_account_id, job_posting_id) do nothing")
            .param(ID, invitation.id())
            .param("recruiter", invitation.recruiter().value())
            .param(CANDIDATE, invitation.candidate().value())
            .param(JOB, invitation.jobPostingId())
            .param("at", utc(invitation.createdAt()))
            .param("origin", invitation.origin().name())
            .update()
        == 1;
  }

  @Override
  public Optional<RecontactInvitation> find(UUID id) {
    return jdbc.sql(SELECT + " where id = :id")
        .param(ID, id)
        .query((rows, n) -> invitationOf(rows))
        .optional();
  }

  @Override
  public List<RecontactInvitation> pendingOf(AccountId candidate) {
    return jdbc.sql(
            SELECT
                + " where candidate_account_id = :candidate and status = 'PENDING'"
                + " order by created_at desc, id")
        .param(CANDIDATE, candidate.value())
        .query((rows, n) -> invitationOf(rows))
        .list();
  }

  @Override
  public boolean decide(
      UUID id, RecontactInvitation.Status status, UUID applicationId, Instant at) {
    return jdbc.sql(
                "update recontact_invitations set status = :status, decided_at = :at,"
                    + " application_id = cast(:application as uuid)"
                    + " where id = :id and status = 'PENDING'")
            .param("status", status.name())
            .param("at", utc(at))
            .param("application", applicationId)
            .param(ID, id)
            .update()
        == 1;
  }

  private static RecontactInvitation invitationOf(ResultSet rows) throws SQLException {
    return new RecontactInvitation(
        rows.getObject(ID, UUID.class),
        new AccountId(rows.getObject("recruiter_account_id", UUID.class)),
        new AccountId(rows.getObject("candidate_account_id", UUID.class)),
        rows.getObject("job_posting_id", UUID.class),
        RecontactInvitation.Status.valueOf(rows.getString("status")),
        rows.getObject("created_at", OffsetDateTime.class).toInstant(),
        RecontactInvitation.Origin.valueOf(rows.getString("origin")));
  }

  private static OffsetDateTime utc(Instant instant) {
    return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
  }
}
