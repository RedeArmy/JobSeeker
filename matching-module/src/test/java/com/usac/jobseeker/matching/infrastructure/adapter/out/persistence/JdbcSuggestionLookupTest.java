package com.usac.jobseeker.matching.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.matching.domain.model.CandidateProfileId;
import com.usac.jobseeker.matching.domain.model.JobPostingId;
import com.usac.jobseeker.matching.infrastructure.MatchingPostgres;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Lo mostrado y la cuenta de un perfil, contra Postgres real (ADR-0032, BR-VIS-12). */
class JdbcSuggestionLookupTest {

  private static final Instant NOW = Instant.parse("2026-12-03T12:00:00Z");

  private final JdbcClient jdbc = JdbcClient.create(MatchingPostgres.dataSource());
  private final JdbcSuggestionLookup lookup = new JdbcSuggestionLookup(jdbc);
  private final JdbcProfileViewLog log = new JdbcProfileViewLog(jdbc);
  private final AccountId recruiter = new AccountId(UUID.randomUUID());
  private final JobPostingId job = new JobPostingId(UUID.randomUUID());

  private CandidateProfileId profileOf(AccountId account, boolean discoverable) {
    CandidateProfileId profile = new CandidateProfileId(UUID.randomUUID());
    jdbc.sql("insert into profile_embeddings (candidate_profile_id, discoverable) values (:p, :d)")
        .param("p", profile.value())
        .param("d", discoverable)
        .update();
    jdbc.sql(
            "insert into profile_embedding_accounts (account_id, candidate_profile_id)"
                + " values (:a, :p)")
        .param("a", account.value())
        .param("p", profile.value())
        .update();
    return profile;
  }

  @Test
  void aProfileCountsAsShownOnlyToItsViewerForItsPostingAndWithinTheWindow() {
    CandidateProfileId profile = profileOf(new AccountId(UUID.randomUUID()), true);
    log.append(recruiter, job, List.of(profile), NOW.minusSeconds(3600));

    assertThat(lookup.shownTo(recruiter, job, profile, NOW.minusSeconds(7200))).isTrue();
    assertThat(lookup.shownTo(recruiter, job, profile, NOW.minusSeconds(60))).isFalse();
    assertThat(
            lookup.shownTo(new AccountId(UUID.randomUUID()), job, profile, NOW.minusSeconds(7200)))
        .isFalse();
    assertThat(
            lookup.shownTo(
                recruiter, new JobPostingId(UUID.randomUUID()), profile, NOW.minusSeconds(7200)))
        .isFalse();
  }

  @Test
  void onlyADiscoverableProfileThatIsNotAnonymizedHasAnAccountToContact() {
    AccountId ana = new AccountId(UUID.randomUUID());
    CandidateProfileId open = profileOf(ana, true);
    CandidateProfileId hidden = profileOf(new AccountId(UUID.randomUUID()), false);
    AccountId gone = new AccountId(UUID.randomUUID());
    CandidateProfileId anonymized = profileOf(gone, true);
    jdbc.sql("update profile_embedding_accounts set anonymized_at = now() where account_id = :a")
        .param("a", gone.value())
        .update();

    assertThat(lookup.contactableAccount(open)).contains(ana);
    assertThat(lookup.contactableAccount(hidden)).isEmpty();
    assertThat(lookup.contactableAccount(anonymized)).isEmpty();
    assertThat(lookup.contactableAccount(new CandidateProfileId(UUID.randomUUID()))).isEmpty();
  }
}
