package com.usac.jobseeker.ats.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.domain.model.AnswerFile;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.infrastructure.AtsPostgres;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.rules.FileType;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Los archivos de respuesta contra PostgreSQL 17 (ADR-0032, ADR-0021). */
class JdbcAnswerFileRepositoryTest {

  private static final Instant NOW = Instant.parse("2026-12-08T10:00:00Z");

  private final JdbcClient jdbc = JdbcClient.create(AtsPostgres.dataSource());
  private final JdbcAnswerFileRepository store = new JdbcAnswerFileRepository(jdbc);
  private final JdbcApplicationRepository applications = new JdbcApplicationRepository(jdbc);
  private final AtsPostgres.Parties parties = AtsPostgres.parties(jdbc);
  private final AccountId owner = new AccountId(parties.account());

  private ApplicationId applied() {
    var submission =
        Application.submit(
            new ApplicationId(UUID.randomUUID()),
            parties.profile(),
            owner,
            parties.job(),
            parties.cvFile(),
            UUID.randomUUID(),
            NOW);
    applications.insertIfNoneOpen(submission.application(), submission.change());
    return submission.application().id();
  }

  private AnswerFile upload(Instant at) {
    var file =
        new AnswerFile(
            UUID.randomUUID(),
            owner,
            "answer/" + UUID.randomUUID(),
            "carta.pdf",
            FileType.PDF,
            1024,
            "a".repeat(64),
            at,
            null,
            false);
    store.insert(file);
    return file;
  }

  @Test
  void aFileRoundTripsAndWaitsUnattached() {
    AnswerFile file = upload(NOW);

    assertThat(store.findById(file.id())).contains(file);
    assertThat(store.findAll(List.of(file.id(), UUID.randomUUID()))).containsExactly(file);
    assertThat(store.countUnattached(owner)).isOne();
    assertThat(store.usable(owner, List.of(file.id()))).containsExactly(file.id());
    assertThat(store.usable(new AccountId(UUID.randomUUID()), List.of(file.id()))).isEmpty();
  }

  // Un archivo se usa una vez y solo su dueño: la sentencia condicional lo impone.
  @Test
  void attachingIsConditionalOnTheOwnerAndOnBeingUnused() {
    AnswerFile file = upload(NOW);
    ApplicationId application = applied();

    assertThat(store.attach(new AccountId(UUID.randomUUID()), List.of(file.id()), application, NOW))
        .isZero();
    assertThat(store.attach(owner, List.of(file.id()), application, NOW)).isOne();
    assertThat(store.attach(owner, List.of(file.id()), application, NOW)).isZero();

    assertThat(store.findById(file.id()).orElseThrow().application()).isEqualTo(application);
    assertThat(store.countUnattached(owner)).isZero();
    assertThat(store.usable(owner, List.of(file.id()))).isEmpty();
  }

  @Test
  void theDatabaseRefusesAMalformedRow() {
    var bad =
        new AnswerFile(
            UUID.randomUUID(),
            owner,
            "answer/" + UUID.randomUUID(),
            "x.pdf",
            FileType.PDF,
            1,
            "no-es-un-hash",
            NOW,
            null,
            false);

    assertThatThrownBy(() -> store.insert(bad)).isInstanceOf(DataIntegrityViolationException.class);
  }

  // BR-DATA-05: borra todo lo del titular, conserva la fila y no repite claves.
  @Test
  void erasingReturnsTheKeysOnceAndKeepsTheRowWithoutTheName() {
    AnswerFile file = upload(NOW);
    ApplicationId application = applied();
    store.attach(owner, List.of(file.id()), application, NOW);
    AnswerFile waiting = upload(NOW);

    assertThat(store.eraseOf(owner))
        .containsExactlyInAnyOrder(file.objectKey(), waiting.objectKey());
    assertThat(store.eraseOf(owner)).isEmpty();

    AnswerFile read = store.findById(file.id()).orElseThrow();
    assertThat(read.erased()).isTrue();
    assertThat(read.displayName()).isEqualTo("archivo");
    assertThat(read.application()).isEqualTo(application);
    assertThat(store.usable(owner, List.of(waiting.id()))).isEmpty();
  }

  @Test
  void onlyOldUnattachedFilesAreDiscarded() {
    AnswerFile old = upload(NOW.minus(Duration.ofDays(2)));
    AnswerFile young = upload(NOW);
    AnswerFile used = upload(NOW.minus(Duration.ofDays(2)));
    store.attach(owner, List.of(used.id()), applied(), NOW);

    List<String> keys = store.discardUnattachedBefore(NOW.minus(Duration.ofDays(1)), 10);

    assertThat(keys).containsExactly(old.objectKey());
    assertThat(store.findById(old.id())).isEmpty();
    assertThat(store.findById(young.id())).isPresent();
    assertThat(store.findById(used.id())).isPresent();
  }

  @Test
  void referencedReportsTheKeysThatHaveARow() {
    AnswerFile file = upload(NOW);

    assertThat(store.referenced(List.of(file.objectKey(), "answer/otra")))
        .isEqualTo(Set.of(file.objectKey()));
    assertThat(store.referenced(List.of())).isEmpty();
  }
}
