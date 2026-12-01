package com.usac.jobseeker.auth.application.usecase.measurement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.auth.application.support.MeasurementPolicy;
import com.usac.jobseeker.auth.application.support.SurveyStorePort;
import com.usac.jobseeker.auth.application.usecase.dismisssurvey.DismissSurveyCommand;
import com.usac.jobseeker.auth.application.usecase.dismisssurvey.DismissSurveyService;
import com.usac.jobseeker.auth.application.usecase.getproductmetrics.GetProductMetricsQuery;
import com.usac.jobseeker.auth.application.usecase.getproductmetrics.GetProductMetricsService;
import com.usac.jobseeker.auth.application.usecase.getproductmetrics.MetricsReadPort;
import com.usac.jobseeker.auth.application.usecase.getsurveystate.GetSurveyStateQuery;
import com.usac.jobseeker.auth.application.usecase.getsurveystate.GetSurveyStateService;
import com.usac.jobseeker.auth.application.usecase.getsurveystate.SurveyState;
import com.usac.jobseeker.auth.application.usecase.recordactivity.RecordActivityCommand;
import com.usac.jobseeker.auth.application.usecase.recordactivity.RecordActivityService;
import com.usac.jobseeker.auth.application.usecase.submitsurvey.SubmitSurveyCommand;
import com.usac.jobseeker.auth.application.usecase.submitsurvey.SubmitSurveyService;
import com.usac.jobseeker.auth.application.usecase.unlinksurveyresponses.UnlinkSurveyResponsesCommand;
import com.usac.jobseeker.auth.application.usecase.unlinksurveyresponses.UnlinkSurveyResponsesService;
import com.usac.jobseeker.auth.domain.model.ActivityCategory;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Los casos de uso de la medición (tdd/product-measurement.md). */
class MeasurementServicesTest implements SurveyStorePort {

  private static final Instant NOW = Instant.parse("2026-12-20T10:00:00Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  private final AccountId account = new AccountId(UUID.randomUUID());
  private final MeasurementPolicy policy =
      new MeasurementPolicy(Duration.ofDays(14), Duration.ofDays(90), 24, 30);
  private final List<String> outcomes = new ArrayList<>();
  private final List<Response> stored = new ArrayList<>();
  private final List<AccountId> locked = new ArrayList<>();
  private Optional<Respondent> person =
      Optional.of(new Respondent(NOW.minus(Duration.ofDays(20)), true, false));
  private Instant answered;
  private Instant dismissed;

  private final GetSurveyStateService state = new GetSurveyStateService(this, policy, CLOCK);
  private final SubmitSurveyService submit =
      new SubmitSurveyService(this, state, (u, o) -> outcomes.add(o), CLOCK);

  @Override
  public Optional<Respondent> respondent(AccountId id) {
    return person;
  }

  @Override
  public Optional<Instant> lastAnswer(AccountId id) {
    return Optional.ofNullable(answered);
  }

  @Override
  public Optional<Instant> lastDismissal(AccountId id) {
    return Optional.ofNullable(dismissed);
  }

  @Override
  public void lock(AccountId id) {
    locked.add(id);
  }

  @Override
  public void insert(Response response) {
    stored.add(response);
    answered = response.answeredAt();
  }

  @Override
  public void dismiss(AccountId id, Instant at) {
    dismissed = at;
  }

  @Override
  public int unlink(AccountId id) {
    return stored.size();
  }

  private SurveyState current() {
    return state.execute(new GetSurveyStateQuery(account));
  }

  private SubmitSurveyCommand full() {
    return new SubmitSurveyCommand(account, Collections.nCopies(10, 4), 9);
  }

  @Test
  void theSurveyIsOfferedAfterTwoWeeksAndAgainAfterNinetyDays() {
    assertThat(current()).isEqualTo(SurveyState.DUE);
    person = Optional.of(new Respondent(NOW.minus(Duration.ofDays(13)), true, false));
    assertThat(current()).isEqualTo(SurveyState.TOO_NEW);
    person = Optional.of(new Respondent(NOW.minus(Duration.ofDays(200)), true, false));
    answered = NOW.minus(Duration.ofDays(89));
    assertThat(current()).isEqualTo(SurveyState.ANSWERED);
    answered = NOW.minus(Duration.ofDays(91));
    assertThat(current()).isEqualTo(SurveyState.DUE);
    new DismissSurveyService(this, (u, o) -> outcomes.add(o), CLOCK)
        .execute(new DismissSurveyCommand(account));
    assertThat(current()).isEqualTo(SurveyState.DISMISSED);
    person = Optional.empty();
    assertThatThrownBy(this::current).isInstanceOf(NotFoundException.class);
  }

  @Test
  void anAnswerIsScoredStoredWithItsRoleAndOnlyOncePerPeriod() {
    submit.execute(full());

    assertThat(stored)
        .singleElement()
        .satisfies(
            r -> {
              assertThat(r.susScore()).isEqualTo(50);
              assertThat(r.npsScore()).isEqualTo(9);
              assertThat(r.asCandidate()).isTrue();
              assertThat(r.asRecruiter()).isFalse();
              assertThat(r.answeredAt()).isEqualTo(NOW);
            });
    assertThat(locked).containsExactly(account);
    var again = full();
    assertThatThrownBy(() -> submit.execute(again)).isInstanceOf(InvalidStateException.class);
    assertThat(stored).hasSize(1);
  }

  @Test
  void anIncompleteAnswerSaysWhatIsMissingAndStoresNothing() {
    Integer[] answers = Collections.nCopies(10, 4).toArray(Integer[]::new);
    answers[2] = null;
    answers[3] = 6;
    var command = new SubmitSurveyCommand(account, Arrays.asList(answers), null);

    assertThatThrownBy(() -> submit.execute(command))
        .isInstanceOfSatisfying(
            ValidationFailedException.class,
            e ->
                assertThat(e.violations())
                    .extracting(v -> v.field())
                    .containsExactly("q3", "q4", "nps"));
    var tooShort = new SubmitSurveyCommand(account, List.of(1), 11);
    assertThatThrownBy(() -> submit.execute(tooShort))
        .isInstanceOf(ValidationFailedException.class);
    assertThat(stored).isEmpty();
  }

  @Test
  void activityIsRecordedByUtcDayAndUnlinkingIsCounted() {
    var days = new ArrayList<LocalDate>();
    new RecordActivityService((id, day, category) -> days.add(day), CLOCK)
        .execute(new RecordActivityCommand(account, ActivityCategory.CV));
    assertThat(days).containsExactly(LocalDate.parse("2026-12-20"));

    var unlink = new UnlinkSurveyResponsesService(this, (u, o) -> outcomes.add(o));
    unlink.execute(new UnlinkSurveyResponsesCommand(account));
    stored.add(null);
    unlink.execute(new UnlinkSurveyResponsesCommand(account));
    assertThat(outcomes).containsExactly("none", "unlinked");
  }

  @Test
  void theMetricsAreByRoleWithoutOperatorsAndOnlyForThem() {
    AccountId operator = new AccountId(UUID.randomUUID());
    var asked = new ArrayList<LocalDate>();
    MetricsReadPort read =
        new MetricsReadPort() {
          @Override
          public List<Cohort> cohort(LocalDate upTo, int from, int to) {
            asked.add(upTo);
            return List.of(
                new Cohort(account, true, false, true),
                new Cohort(new AccountId(UUID.randomUUID()), true, true, false),
                new Cohort(operator, true, false, true));
          }

          @Override
          public List<Answer> answers() {
            // La del operador no cuenta; la que perdió el vínculo, sí.
            return List.of(
                new Answer(account, true, false, 80, 10),
                new Answer(null, false, true, 60, 3),
                new Answer(operator, true, true, 0, 0));
          }
        };
    var service =
        new GetProductMetricsService(
            operator::equals, read, policy, (u, o) -> outcomes.add(o), CLOCK);

    var found = service.execute(new GetProductMetricsQuery(operator));

    // El día 30 tiene que haber terminado entero.
    assertThat(asked).containsExactly(LocalDate.parse("2026-11-19"));
    assertThat(found.all().adoption().n()).isEqualTo(2);
    assertThat(found.all().adoption().rate()).isEqualTo(0.5);
    assertThat(found.all().sus().mean()).isEqualTo(70);
    assertThat(found.candidates().sus().n()).isOne();
    assertThat(found.recruiters().adoption().n()).isOne();
    assertThat(found.recruiters().nps().score()).isEqualTo(-100);
    var stranger = new GetProductMetricsQuery(account);
    assertThatThrownBy(() -> service.execute(stranger)).isInstanceOf(NotFoundException.class);
  }
}
