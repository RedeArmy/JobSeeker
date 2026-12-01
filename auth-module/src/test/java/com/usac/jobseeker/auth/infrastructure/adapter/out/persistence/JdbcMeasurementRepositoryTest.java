package com.usac.jobseeker.auth.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.application.support.SurveyStorePort;
import com.usac.jobseeker.auth.application.usecase.getproductmetrics.MetricsReadPort;
import com.usac.jobseeker.auth.domain.model.ActivityCategory;
import com.usac.jobseeker.auth.infrastructure.AuthPostgres;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * La medición contra PostgreSQL 17 (ADR-0032). La base es compartida: las cuentas de esta prueba se
 * registran en un pasado lejano propio y solo se miran las suyas.
 */
class JdbcMeasurementRepositoryTest {

  private static final LocalDate REGISTERED = LocalDate.parse("2001-03-10");

  private final JdbcClient jdbc = JdbcClient.create(AuthPostgres.dataSource());
  private final JdbcMeasurementRepository repository = new JdbcMeasurementRepository(jdbc);

  // Registrada a las 23:30 UTC: el día de registro es el UTC, no el de la zona de la conexión.
  private AccountId account(LocalDate day) {
    AccountId id = new AccountId(UUID.randomUUID());
    jdbc.sql(
            "insert into accounts (id, is_candidate_enabled, created_at)"
                + " values (:id, true, :at)")
        .param("id", id.value())
        .param("at", day.atTime(23, 30).atOffset(ZoneOffset.UTC))
        .update();
    return id;
  }

  private MetricsReadPort.Cohort of(AccountId id, LocalDate upTo) {
    return repository.cohort(upTo, 24, 30).stream()
        .filter(c -> c.account().equals(id))
        .findFirst()
        .orElse(null);
  }

  private boolean activeOnDay(int offset) {
    AccountId id = account(REGISTERED);
    repository.record(id, REGISTERED.plusDays(offset), ActivityCategory.CV);
    return of(id, REGISTERED).active();
  }

  @Test
  void onlyActivityBetweenTheDays24And30CountsForAdoption() {
    assertThat(activeOnDay(23)).isFalse();
    assertThat(activeOnDay(24)).isTrue();
    assertThat(activeOnDay(30)).isTrue();
    assertThat(activeOnDay(31)).isFalse();
    assertThat(of(account(REGISTERED), REGISTERED).active()).isFalse();
  }

  @Test
  void theCohortLeavesOutWhoRegisteredAfterTheCutAndTheSameRowIsKeptOnce() {
    AccountId late = account(REGISTERED.plusDays(1));
    AccountId early = account(REGISTERED);
    repository.record(early, REGISTERED, ActivityCategory.PROFILE);
    repository.record(early, REGISTERED, ActivityCategory.PROFILE);

    assertThat(of(late, REGISTERED)).isNull();
    assertThat(of(early, REGISTERED).candidate()).isTrue();
    assertThat(of(early, REGISTERED).recruiter()).isFalse();
    assertThat(
            jdbc.sql("select count(*) from account_activity where account_id = :id")
                .param("id", early.value())
                .query(Long.class)
                .single())
        .isOne();
  }

  @Test
  void answersAndDismissalsAreReadBackAndUnlinkingKeepsTheAnswer() {
    AccountId id = account(REGISTERED);
    Instant at = Instant.parse("2001-05-01T10:00:00Z");
    assertThat(repository.respondent(id))
        .get()
        .extracting(SurveyStorePort.Respondent::candidate)
        .isEqualTo(true);
    assertThat(repository.lastAnswer(id)).isEmpty();
    assertThat(repository.lastDismissal(id)).isEmpty();
    repository.lock(id);
    repository.dismiss(id, at);
    repository.dismiss(id, at.plusSeconds(60));
    repository.insert(
        new SurveyStorePort.Response(id, true, false, Collections.nCopies(10, 3), 50, 7, at));

    assertThat(repository.lastDismissal(id)).contains(at.plusSeconds(60));
    assertThat(repository.lastAnswer(id)).contains(at);
    long before = repository.answers().size();

    assertThat(repository.unlink(id)).isOne();
    assertThat(repository.unlink(id)).isZero();
    assertThat(repository.lastAnswer(id)).isEmpty();
    assertThat(repository.lastDismissal(id)).isEmpty();
    assertThat(repository.answers())
        .hasSize((int) before)
        .anySatisfy(a -> assertThat(a.npsScore()).isEqualTo(7));
  }
}
