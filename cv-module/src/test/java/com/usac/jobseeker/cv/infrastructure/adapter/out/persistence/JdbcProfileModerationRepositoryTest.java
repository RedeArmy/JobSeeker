package com.usac.jobseeker.cv.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.cv.domain.model.CandidateDetails;
import com.usac.jobseeker.cv.domain.model.CandidateProfile;
import com.usac.jobseeker.cv.domain.model.CandidateProfileId;
import com.usac.jobseeker.cv.infrastructure.CvPostgres;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Los perfiles retirados contra Postgres real: una sola vez, con su cuenta y su versión. */
class JdbcProfileModerationRepositoryTest {

  private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");

  private final JdbcClient jdbc = JdbcClient.create(CvPostgres.dataSource());
  private final JdbcProfileModerationRepository moderation =
      new JdbcProfileModerationRepository(jdbc);
  private final JdbcCandidateProfileRepository profiles = new JdbcCandidateProfileRepository(jdbc);

  private CandidateProfile profile() {
    AccountId account = new AccountId(UUID.randomUUID());
    jdbc.sql("insert into accounts (id, is_candidate_enabled) values (:id, true)")
        .param("id", account.value())
        .update();
    var created =
        CandidateProfile.create(
            new CandidateProfileId(UUID.randomUUID()),
            account,
            CandidateDetails.of(
                "ana@example.test", null, null, null, null, null, null, null, null, null),
            NOW);
    assertThat(profiles.insertIfAbsent(created)).isTrue();
    return created;
  }

  @Test
  void hidingReturnsTheAccountAndVersionOnceAndNothingTheSecondTime() {
    var profile = profile();

    var first = moderation.hide(profile.id().value(), NOW);
    var second = moderation.hide(profile.id().value(), NOW.plusSeconds(5));

    assertThat(first).isPresent();
    assertThat(first.get().accountId()).isEqualTo(profile.accountId().value());
    assertThat(first.get().version()).isEqualTo(profile.version());
    assertThat(second).isEmpty();
  }

  @Test
  void anUnknownProfileCannotBeHidden() {
    assertThat(moderation.hide(UUID.randomUUID(), NOW)).isEmpty();
  }

  @Test
  void theBatchReadReturnsOnlyTheHiddenAmongThoseAskedAndHandlesAnEmptyList() {
    var hidden = profile();
    var visible = profile();
    moderation.hide(hidden.id().value(), NOW);

    assertThat(
            moderation.hiddenAmong(
                List.of(hidden.id().value(), visible.id().value(), UUID.randomUUID())))
        .isEqualTo(Set.of(hidden.id().value()));
    assertThat(moderation.hiddenAmong(List.of())).isEmpty();
  }

  // TD-089: devolver quita el retiro una sola vez y deja la cuenta y la versión para el evento.
  @Test
  void restoringRemovesTheRemovalOnceAndALaterHideWorksAgain() {
    var profile = profile();
    moderation.hide(profile.id().value(), NOW);

    var restored = moderation.restore(profile.id().value());

    assertThat(restored).isPresent();
    assertThat(restored.get().accountId()).isEqualTo(profile.accountId().value());
    assertThat(restored.get().version()).isEqualTo(profile.version());
    assertThat(moderation.hiddenAmong(List.of(profile.id().value()))).isEmpty();
    assertThat(moderation.restore(profile.id().value())).isEmpty();
    assertThat(moderation.hide(profile.id().value(), NOW.plusSeconds(9))).isPresent();
  }

  @Test
  void anUnknownOrNeverRemovedProfileCannotBeRestored() {
    assertThat(moderation.restore(UUID.randomUUID())).isEmpty();
    assertThat(moderation.restore(profile().id().value())).isEmpty();
  }
}
