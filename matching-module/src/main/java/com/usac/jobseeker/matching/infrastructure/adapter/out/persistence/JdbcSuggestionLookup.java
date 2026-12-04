package com.usac.jobseeker.matching.infrastructure.adapter.out.persistence;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.matching.application.usecase.resolvesuggestedcandidate.SuggestionLookupPort;
import com.usac.jobseeker.matching.domain.model.CandidateProfileId;
import com.usac.jobseeker.matching.domain.model.JobPostingId;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Lo mostrado y la cuenta de un perfil, con lo que `matching` ya guarda (ADR-0032). */
public class JdbcSuggestionLookup implements SuggestionLookupPort {

  private static final String PROFILE = "profile";

  private final JdbcClient jdbc;

  public JdbcSuggestionLookup(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public boolean shownTo(
      AccountId viewer, JobPostingId job, CandidateProfileId profile, Instant since) {
    return Boolean.TRUE.equals(
        jdbc.sql(
                "select exists (select 1 from profile_view_log where viewer_account_id = :viewer"
                    + " and job_posting_id = :job and candidate_profile_id = :profile"
                    + " and viewed_at >= :since)")
            .param("viewer", viewer.value())
            .param("job", job.value())
            .param(PROFILE, profile.value())
            .param("since", OffsetDateTime.ofInstant(since, ZoneOffset.UTC))
            .query(Boolean.class)
            .single());
  }

  // La copia de `discoverable` y la lápida de anonimización son de `matching`: no se pregunta a
  // `cv` (data-model §4.7.1).
  @Override
  public Optional<AccountId> contactableAccount(CandidateProfileId profile) {
    return jdbc.sql(
            "select a.account_id from profile_embedding_accounts a"
                + " join profile_embeddings e on e.candidate_profile_id = a.candidate_profile_id"
                + " where a.candidate_profile_id = :profile and a.anonymized_at is null"
                + " and e.discoverable")
        .param(PROFILE, profile.value())
        .query((rows, n) -> new AccountId(rows.getObject("account_id", UUID.class)))
        .optional();
  }
}
