package com.usac.jobseeker.ats.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.ApplicationNote;
import com.usac.jobseeker.ats.infrastructure.AtsPostgres;
import com.usac.jobseeker.ats.infrastructure.AtsPostgres.Parties;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Las notas internas contra Postgres real: autor, vaciado al anonimizar y restricciones. */
class JdbcApplicationNotesRepositoryTest {

  private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MICROS);

  private final JdbcClient jdbc = JdbcClient.create(AtsPostgres.dataSource());
  private final JdbcApplicationNotesRepository store = new JdbcApplicationNotesRepository(jdbc);
  private final JdbcApplicationRepository applications = new JdbcApplicationRepository(jdbc);
  private final Parties parties = AtsPostgres.parties(jdbc);
  private final AccountId author = new AccountId(AtsPostgres.account(jdbc, false, true));

  private UUID applied() {
    Application.Transition t =
        Application.submit(
            new ApplicationId(UUID.randomUUID()),
            parties.profile(),
            new AccountId(parties.account()),
            parties.job(),
            parties.cvFile(),
            UUID.randomUUID(),
            NOW);
    applications.insertIfNoneOpen(t.application(), t.change());
    return t.application().id().value();
  }

  private ApplicationNote note(UUID application, String body, Instant at) {
    return new ApplicationNote(UUID.randomUUID(), application, author, body, at, at, false);
  }

  @Test
  void aNoteIsReadBackOldestFirstWithEveryField() {
    UUID application = applied();
    ApplicationNote second = note(application, "Línea 1\nLínea 2", NOW.plusSeconds(5));
    ApplicationNote first = note(application, "primera", NOW);
    store.insert(second);
    store.insert(first);

    assertThat(store.findByApplication(application)).containsExactly(first, second);
    assertThat(store.findByApplication(UUID.randomUUID())).isEmpty();
  }

  @Test
  void onlyTheAuthorUpdatesOrDeletes() {
    UUID application = applied();
    ApplicationNote mine = note(application, "mía", NOW);
    store.insert(mine);
    AccountId other = new AccountId(AtsPostgres.account(jdbc, false, true));

    assertThat(store.update(mine.id(), other, "ajena", NOW)).isFalse();
    assertThat(store.delete(mine.id(), other)).isFalse();
    assertThat(store.update(mine.id(), author, "editada", NOW.plusSeconds(9))).isTrue();
    assertThat(store.findByApplication(application))
        .singleElement()
        .satisfies(
            n -> {
              assertThat(n.body()).isEqualTo("editada");
              assertThat(n.createdAt()).isEqualTo(NOW);
              assertThat(n.updatedAt()).isEqualTo(NOW.plusSeconds(9));
            });
    assertThat(store.delete(mine.id(), author)).isTrue();
    assertThat(store.findByApplication(application)).isEmpty();
  }

  // BR-DATA-05: el texto se vacía, la fila queda con sus fechas y ya no se puede editar.
  @Test
  void erasingTheCandidateEmptiesTheTextKeepsTheRowAndBlocksEditing() {
    UUID application = applied();
    ApplicationNote mine = note(application, "habla de la persona", NOW);
    store.insert(mine);

    assertThat(store.eraseNotesOf(new AccountId(parties.account()), NOW.plusSeconds(1))).isOne();
    assertThat(store.eraseNotesOf(new AccountId(parties.account()), NOW.plusSeconds(2))).isZero();

    assertThat(store.findByApplication(application))
        .singleElement()
        .satisfies(
            n -> {
              assertThat(n.body()).isEmpty();
              assertThat(n.erased()).isTrue();
              assertThat(n.createdAt()).isEqualTo(NOW);
            });
    assertThat(store.update(mine.id(), author, "revivir", NOW)).isFalse();
  }

  @Test
  void anotherCandidatesNotesAreNeverErased() {
    UUID application = applied();
    store.insert(note(application, "intacta", NOW));

    assertThat(store.eraseNotesOf(new AccountId(UUID.randomUUID()), NOW)).isZero();
    assertThat(store.findByApplication(application))
        .singleElement()
        .extracting(ApplicationNote::body)
        .isEqualTo("intacta");
  }

  @Test
  void theDatabaseRefusesABlankOrOversizedLiveNote() {
    UUID application = applied();

    var note2 = note(application, "   ", NOW);
    assertThatThrownBy(() -> store.insert(note2))
        .isInstanceOf(DataIntegrityViolationException.class);
    var note3 = note(application, "x".repeat(2001), NOW);
    assertThatThrownBy(() -> store.insert(note3))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
