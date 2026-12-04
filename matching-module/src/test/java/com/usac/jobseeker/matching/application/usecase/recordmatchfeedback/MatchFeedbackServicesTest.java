package com.usac.jobseeker.matching.application.usecase.recordmatchfeedback;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.SuggestionsDeniedException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import com.usac.jobseeker.matching.application.usecase.calculatecompatibilityscore.InMemoryScoreStore;
import com.usac.jobseeker.matching.application.usecase.listmatchfeedback.FeedbackPair;
import com.usac.jobseeker.matching.application.usecase.listmatchfeedback.ListMatchFeedbackService;
import com.usac.jobseeker.matching.application.usecase.resolvesuggestedcandidate.SuggestionLookupPort;
import com.usac.jobseeker.matching.domain.model.AlgorithmVersion;
import com.usac.jobseeker.matching.domain.model.CandidateProfileId;
import com.usac.jobseeker.matching.domain.model.CompatibilityScore;
import com.usac.jobseeker.matching.domain.model.JobPostingId;
import com.usac.jobseeker.matching.domain.model.MatchFeedback;
import com.usac.jobseeker.matching.domain.model.ScoreBreakdown;
import com.usac.jobseeker.matching.domain.model.ScoreReason;
import com.usac.jobseeker.matching.domain.model.StoredScore;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Valorar un puntaje que se vio, y la lista para elegir qué etiquetar (BR-MATCH-11). */
class MatchFeedbackServicesTest {

  private static final Instant NOW = Instant.parse("2026-12-03T12:00:00Z");

  private final AccountId recruiter = new AccountId(UUID.randomUUID());
  private final AccountId candidate = new AccountId(UUID.randomUUID());
  private final AccountId operator = new AccountId(UUID.randomUUID());
  private final CandidateProfileId profile = new CandidateProfileId(UUID.randomUUID());
  private final JobPostingId job = new JobPostingId(UUID.randomUUID());
  private final InMemoryScoreStore scores = new InMemoryScoreStore();
  private final FakeFeedback store = new FakeFeedback();
  private final List<String> counted = new ArrayList<>();
  private boolean shown = true;
  private Optional<RecruiterVerification> verification =
      Optional.of(RecruiterVerification.VERIFIED);

  private final SuggestionLookupPort lookup =
      new SuggestionLookupPort() {
        @Override
        public boolean shownTo(
            AccountId viewer, JobPostingId j, CandidateProfileId p, Instant since) {
          return shown && viewer.equals(recruiter) && j.equals(job) && p.equals(profile);
        }

        @Override
        public Optional<AccountId> contactableAccount(CandidateProfileId p) {
          return Optional.empty();
        }
      };
  private final RecordMatchFeedbackService recordFeedback =
      new RecordMatchFeedbackService(
          store,
          scores,
          new RecordMatchFeedbackService.Visibility(
              account -> verification, lookup, Duration.ofDays(90)),
          (u, o) -> counted.add(o),
          Clock.fixed(NOW, ZoneOffset.UTC));

  private void scored(double overall) {
    scores.put(
        new StoredScore(
            profile,
            job,
            new CompatibilityScore(
                overall,
                new ScoreBreakdown(List.of(), false, 0, 0, 0, 0),
                new AlgorithmVersion("1", "modelo", "a".repeat(64), "b".repeat(64)),
                false),
            ScoreReason.SUGGESTED,
            NOW));
  }

  private void asRecruiter(String verdict, String reason) {
    recordFeedback.execute(
        new RecordMatchFeedbackCommand(
            recruiter, true, job.value(), profile.value(), verdict, reason));
  }

  private void asCandidate(String verdict, String reason) {
    recordFeedback.execute(
        new RecordMatchFeedbackCommand(candidate, false, job.value(), null, verdict, reason));
  }

  @Test
  void theRecruiterRatesAShownSuggestionAndTheScoreAndVersionAreKept() {
    scored(82);

    asRecruiter("NOT_USEFUL", "EXPERIENCE");

    MatchFeedback saved = store.rows.get(MatchFeedback.Role.RECRUITER);
    assertThat(saved.profile()).isEqualTo(profile);
    assertThat(saved.reason()).isEqualTo(MatchFeedback.Reason.EXPERIENCE);
    assertThat(saved.overall()).isEqualTo(82);
    assertThat(saved.algorithmVersion()).startsWith("1");
    assertThat(saved.calibrated()).isFalse();
    assertThat(counted).containsExactly("not_useful");
  }

  @Test
  void theCandidateRatesTheirOwnScoreOnlyIfTheyHaveOne() {
    store.profiles.put(candidate, profile);

    assertThatThrownBy(() -> asCandidate("USEFUL", null)).isInstanceOf(NotFoundException.class);
    scored(55);
    asCandidate("USEFUL", null);

    assertThat(store.rows.get(MatchFeedback.Role.CANDIDATE).verdict())
        .isEqualTo(MatchFeedback.Verdict.USEFUL);
    store.profiles.clear();
    assertThatThrownBy(() -> asCandidate("USEFUL", null)).isInstanceOf(NotFoundException.class);
  }

  @Test
  void aProfileNotShownOrARecruiterWithoutTrustCannotRate() {
    scored(60);
    shown = false;
    assertThatThrownBy(() -> asRecruiter("USEFUL", null)).isInstanceOf(NotFoundException.class);
    shown = true;
    verification = Optional.of(RecruiterVerification.SUSPENDED);
    assertThatThrownBy(() -> asRecruiter("USEFUL", null))
        .isInstanceOf(SuggestionsDeniedException.class);
    assertThat(store.rows).isEmpty();
  }

  // Sin texto libre: solo la lista cerrada, y un «no útil» sin motivo no ayuda a elegir.
  @Test
  void aVerdictOrReasonOutsideTheListOrANegativeWithoutReasonIsRejected() {
    scored(60);

    assertThatThrownBy(() -> asRecruiter("A_VECES", "OTRA_COSA"))
        .isInstanceOfSatisfying(
            ValidationFailedException.class,
            e ->
                assertThat(e.violations())
                    .extracting(v -> v.field())
                    .containsExactly("verdict", "reason"));
    assertThatThrownBy(() -> asRecruiter("NOT_USEFUL", " "))
        .isInstanceOfSatisfying(
            ValidationFailedException.class,
            e -> assertThat(e.violations()).extracting(v -> v.code()).containsExactly("REQUIRED"));
    assertThat(store.rows).isEmpty();
  }

  @Test
  void operatorsSeeTheDisagreementsFirstAndNobodyElseSeesAnything() {
    var list = new ListMatchFeedbackService(store, account -> account.equals(operator));
    scored(85);
    asRecruiter("USEFUL", null);
    store.profiles.put(candidate, profile);
    asCandidate("NOT_USEFUL", "SALARY");
    CandidateProfileId other = new CandidateProfileId(UUID.randomUUID());
    store.extra.add(
        new MatchFeedback(
            other,
            job,
            MatchFeedback.Role.RECRUITER,
            recruiter,
            MatchFeedback.Verdict.USEFUL,
            null,
            60,
            false,
            "1",
            NOW.plusSeconds(60)));

    List<FeedbackPair> pairs = list.execute(operator, 50);

    assertThat(pairs).hasSize(3);
    assertThat(pairs.subList(0, 2))
        .allSatisfy(p -> assertThat(p.disagreement()).isEqualTo("SIDES_DISAGREE"));
    assertThat(pairs.get(2).disagreement()).isNull();
    assertThatThrownBy(() -> list.execute(recruiter, 50)).isInstanceOf(NotFoundException.class);
  }

  @Test
  void aHighScoreCalledNotUsefulOrALowOneCalledUsefulIsFlagged() {
    var list = new ListMatchFeedbackService(store, account -> true);
    store.extra.add(feedback(UUID.randomUUID(), MatchFeedback.Verdict.NOT_USEFUL, 90));
    store.extra.add(feedback(UUID.randomUUID(), MatchFeedback.Verdict.USEFUL, 20));

    assertThat(list.execute(operator, 50))
        .extracting(FeedbackPair::disagreement)
        .containsExactlyInAnyOrder("HIGH_SCORE_NOT_USEFUL", "LOW_SCORE_USEFUL");
    // Un límite fuera de rango se acota: al menos una fila, nunca toda la tabla.
    assertThat(list.execute(operator, 0)).hasSize(1);
  }

  private MatchFeedback feedback(UUID profileId, MatchFeedback.Verdict verdict, double overall) {
    return new MatchFeedback(
        new CandidateProfileId(profileId),
        job,
        MatchFeedback.Role.RECRUITER,
        recruiter,
        verdict,
        verdict == MatchFeedback.Verdict.NOT_USEFUL ? MatchFeedback.Reason.OTHER : null,
        overall,
        false,
        "1",
        NOW);
  }

  private static final class FakeFeedback implements MatchFeedbackStorePort {
    final Map<MatchFeedback.Role, MatchFeedback> rows = new EnumMap<>(MatchFeedback.Role.class);
    final List<MatchFeedback> extra = new ArrayList<>();
    final Map<AccountId, CandidateProfileId> profiles = new HashMap<>();

    @Override
    public void save(MatchFeedback feedback) {
      rows.put(feedback.role(), feedback);
    }

    @Override
    public List<MatchFeedback> latest(int limit) {
      List<MatchFeedback> all = new ArrayList<>(rows.values());
      all.addAll(extra);
      return all.subList(0, Math.min(limit, all.size()));
    }

    @Override
    public Optional<CandidateProfileId> profileOf(AccountId account) {
      return Optional.ofNullable(profiles.get(account));
    }
  }
}
