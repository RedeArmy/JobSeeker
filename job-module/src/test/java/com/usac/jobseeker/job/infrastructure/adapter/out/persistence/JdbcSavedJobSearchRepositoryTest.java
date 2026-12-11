package com.usac.jobseeker.job.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.domain.model.SavedJobSearch;
import com.usac.jobseeker.job.domain.model.SearchAlertFrequency;
import com.usac.jobseeker.job.domain.model.WorkModality;
import com.usac.jobseeker.job.infrastructure.JobPostgres;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Las búsquedas guardadas contra Postgres real: tope, ámbito por cuenta y barrido de las debidas.
 */
class JdbcSavedJobSearchRepositoryTest {

  private static final Instant T0 = Instant.parse("2001-01-01T00:00:00Z");

  private final JdbcClient jdbc = JdbcClient.create(JobPostgres.dataSource());
  private final JdbcSavedJobSearchRepository store = new JdbcSavedJobSearchRepository(jdbc);

  private AccountId candidate() {
    UUID id = UUID.randomUUID();
    jdbc.sql("insert into accounts (id, is_candidate_enabled) values (:id, true)")
        .param("id", id)
        .update();
    return new AccountId(id);
  }

  private SavedJobSearch search(
      AccountId by, String text, SearchAlertFrequency frequency, Instant at) {
    return SavedJobSearch.create(
        UUID.randomUUID(), by, text, WorkModality.REMOTE, "GT", frequency, at);
  }

  @Test
  void aSearchIsReadBackNewestFirstWithEveryField() {
    AccountId by = candidate();
    SavedJobSearch old =
        search(by, "uno", SearchAlertFrequency.DAILY, Instant.now().truncatedTo(ChronoUnit.MICROS));
    SavedJobSearch recent =
        search(by, null, SearchAlertFrequency.WEEKLY, old.createdAt().plusSeconds(5));

    assertThat(store.insertIfUnderLimit(old, 10)).isTrue();
    assertThat(store.insertIfUnderLimit(recent, 10)).isTrue();

    assertThat(store.findByAccount(by)).containsExactly(recent, old);
    assertThat(store.findByAccount(candidate())).isEmpty();
  }

  @Test
  void theLimitIsEnforcedPerAccountWithoutAffectingAnother() {
    AccountId by = candidate();
    for (int i = 0; i < 3; i++) {
      assertThat(store.insertIfUnderLimit(search(by, "b" + i, SearchAlertFrequency.DAILY, T0), 3))
          .isTrue();
    }

    assertThat(store.insertIfUnderLimit(search(by, "una más", SearchAlertFrequency.DAILY, T0), 3))
        .isFalse();
    assertThat(
            store.insertIfUnderLimit(
                search(candidate(), "otra cuenta", SearchAlertFrequency.DAILY, T0), 3))
        .isTrue();
    assertThat(store.findByAccount(by)).hasSize(3);
  }

  @Test
  void onlyTheOwnerDeletesAndErasingTakesEveryOneOfTheAccount() {
    AccountId by = candidate();
    SavedJobSearch mine = search(by, "mía", SearchAlertFrequency.DAILY, T0);
    store.insertIfUnderLimit(mine, 10);
    store.insertIfUnderLimit(search(by, "otra mía", SearchAlertFrequency.DAILY, T0), 10);

    assertThat(store.delete(mine.id(), candidate())).isFalse();
    assertThat(store.delete(mine.id(), by)).isTrue();
    assertThat(store.eraseOf(by)).isOne();
    assertThat(store.eraseOf(by)).isZero();
    assertThat(store.findByAccount(by)).isEmpty();
  }

  // El barrido trae solo lo que toca según la frecuencia de cada fila, las más atrasadas primero.
  @Test
  void dueSearchesDependOnEachFrequencyAndGoOldestFirst() {
    AccountId by = candidate();
    Instant base = Instant.parse("2002-01-01T00:00:00Z");
    SavedJobSearch daily = search(by, "diaria", SearchAlertFrequency.DAILY, base);
    SavedJobSearch weekly =
        search(by, "semanal", SearchAlertFrequency.WEEKLY, base.plusSeconds(60));
    store.insertIfUnderLimit(daily, 10);
    store.insertIfUnderLimit(weekly, 10);

    assertThat(store.findDue(base.plusSeconds(3600), 1000))
        .extracting(SavedJobSearch::id)
        .doesNotContain(daily.id(), weekly.id());
    assertThat(store.findDue(base.plusSeconds(86_400 + 1), 1000))
        .extracting(SavedJobSearch::id)
        .contains(daily.id())
        .doesNotContain(weekly.id());
    assertThat(store.findDue(base.plusSeconds(7 * 86_400 + 61), 1000))
        .extracting(SavedJobSearch::id)
        .containsSubsequence(daily.id(), weekly.id());
    assertThat(store.findDue(base.plusSeconds(8 * 86_400), 1)).hasSize(1);

    store.markChecked(daily.id(), base.plusSeconds(8 * 86_400));
    assertThat(store.findDue(base.plusSeconds(8 * 86_400), 1000))
        .extracting(SavedJobSearch::id)
        .doesNotContain(daily.id());
  }

  @Test
  void theDatabaseRefusesASearchWithNothingToLookFor() {
    AccountId by = candidate();

    assertThatThrownBy(
            () ->
                jdbc.sql(
                        "insert into saved_job_searches (id, account_id, frequency, created_at,"
                            + " last_checked_at) values (:id, :by, 'DAILY', now(), now())")
                    .param("id", UUID.randomUUID())
                    .param("by", by.value())
                    .update())
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  // Una búsqueda sin modalidad ni texto (solo el país) se guarda y se lee de vuelta.
  @Test
  void aSearchWithoutModalityIsStoredAndReadBack() {
    AccountId by = candidate();
    SavedJobSearch onlyCountry =
        SavedJobSearch.create(
            UUID.randomUUID(),
            by,
            null,
            null,
            "SV",
            SearchAlertFrequency.DAILY,
            Instant.now().truncatedTo(ChronoUnit.MICROS));

    assertThat(store.insertIfUnderLimit(onlyCountry, 10)).isTrue();

    assertThat(store.findByAccount(by)).containsExactly(onlyCountry);
  }
}
