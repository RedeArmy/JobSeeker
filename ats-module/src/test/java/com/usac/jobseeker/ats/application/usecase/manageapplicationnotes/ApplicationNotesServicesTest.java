package com.usac.jobseeker.ats.application.usecase.manageapplicationnotes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.InMemoryApplications;
import com.usac.jobseeker.ats.application.support.InMemoryNotes;
import com.usac.jobseeker.ats.application.usecase.eraseapplicationnotes.EraseApplicationNotesService;
import com.usac.jobseeker.ats.application.usecase.listapplicationnotes.ListApplicationNotesQuery;
import com.usac.jobseeker.ats.application.usecase.listapplicationnotes.ListApplicationNotesService;
import com.usac.jobseeker.ats.domain.model.Application;
import com.usac.jobseeker.ats.domain.model.ApplicationId;
import com.usac.jobseeker.ats.domain.model.ApplicationNote;
import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** REQ-R-02: notas internas del reclutador sobre una postulación, que el candidato no ve. */
class ApplicationNotesServicesTest {

  private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");

  private final AccountId recruiter = new AccountId(UUID.randomUUID());
  private final AccountId backup = new AccountId(UUID.randomUUID());
  private final UUID job = UUID.randomUUID();
  private final InMemoryApplications applications = new InMemoryApplications();
  private final InMemoryNotes notes = new InMemoryNotes();
  private final List<String> metrics = new ArrayList<>();
  private final List<AuditEntry> audit = new ArrayList<>();
  private boolean isRecruiter = true;

  private final ActorCapabilityPort capabilities =
      new ActorCapabilityPort() {
        @Override
        public boolean isCandidate(AccountId accountId) {
          return false;
        }

        @Override
        public boolean isRecruiter(AccountId accountId) {
          return isRecruiter;
        }
      };

  // Quien gestiona la vacante es el dueño y, si la heredó, su respaldo.
  private final com.usac.jobseeker.ats.application.support.OwnedJobPort jobs =
      (owner, jobId) ->
          (owner.equals(recruiter) || owner.equals(backup)) && jobId.equals(job)
              ? Optional.of("PUBLISHED")
              : Optional.empty();

  private final ManageApplicationNotesService manage =
      new ManageApplicationNotesService(
          capabilities,
          jobs,
          applications,
          notes,
          new ManageApplicationNotesService.Records((u, o) -> metrics.add(o), audit::add),
          UUID::randomUUID,
          Clock.fixed(NOW, ZoneOffset.UTC));
  private final ListApplicationNotesService list =
      new ListApplicationNotesService(capabilities, jobs, applications, notes, audit::add);

  private UUID applied() {
    return applications
        .put(
            Application.submit(
                new ApplicationId(UUID.randomUUID()),
                UUID.randomUUID(),
                new AccountId(UUID.randomUUID()),
                job,
                UUID.randomUUID(),
                UUID.randomUUID(),
                NOW))
        .id()
        .value();
  }

  @Test
  void addingKeepsTheTextCleanAndAuditsWithoutTheText() {
    UUID application = applied();

    List<ApplicationNote> all =
        manage.execute(
            new ManageApplicationNotesCommand.Add(
                recruiter, application, "  Pidió remoto \n y 4 días  "));

    assertThat(all)
        .singleElement()
        .satisfies(
            n -> {
              assertThat(n.body()).isEqualTo("Pidió remoto \n y 4 días");
              assertThat(n.isBy(recruiter)).isTrue();
            });
    assertThat(audit)
        .singleElement()
        .satisfies(
            a -> {
              assertThat(a.action()).isEqualTo("NOTE_ADDED");
              assertThat(a.details()).isEmpty();
            });
    assertThat(metrics).containsExactly("add");
  }

  @Test
  void aBlankTooLongOrControlTextIsRejectedWithItsField() {
    UUID application = applied();

    for (String bad : new String[] {null, "  ", "x".repeat(2001), "a\u0000b"}) {
      assertThatThrownBy(
              () ->
                  manage.execute(
                      new ManageApplicationNotesCommand.Add(recruiter, application, bad)))
          .isInstanceOf(ValidationFailedException.class);
    }
    assertThat(notes.rows).isEmpty();
  }

  @Test
  void onlyTheAuthorEditsOrRemovesAndAnotherManagerSeesTheNoteButCannotTouchIt() {
    UUID application = applied();
    UUID id =
        manage
            .execute(new ManageApplicationNotesCommand.Add(recruiter, application, "mía"))
            .get(0)
            .id();

    assertThat(list.execute(new ListApplicationNotesQuery(backup, application))).hasSize(1);
    assertThatThrownBy(
            () ->
                manage.execute(
                    new ManageApplicationNotesCommand.Edit(backup, application, id, "x")))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(
            () -> manage.execute(new ManageApplicationNotesCommand.Remove(backup, application, id)))
        .isInstanceOf(NotFoundException.class);

    assertThat(
            manage.execute(
                new ManageApplicationNotesCommand.Edit(recruiter, application, id, "editada")))
        .singleElement()
        .extracting(ApplicationNote::body)
        .isEqualTo("editada");
    assertThat(manage.execute(new ManageApplicationNotesCommand.Remove(recruiter, application, id)))
        .isEmpty();
    assertThat(audit)
        .extracting(AuditEntry::action)
        .containsExactly("NOTE_ADDED", "NOTES_VIEWED", "NOTE_EDITED", "NOTE_REMOVED");
  }

  @Test
  void anotherJobsOrYourOwnApplicationDoesNotExistAndANonRecruiterIsForbidden() {
    UUID application = applied();
    var stranger = new AccountId(UUID.randomUUID());
    UUID own =
        applications
            .put(
                Application.submit(
                    new ApplicationId(UUID.randomUUID()),
                    UUID.randomUUID(),
                    recruiter,
                    job,
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    NOW))
            .id()
            .value();

    assertThatThrownBy(
            () -> manage.execute(new ManageApplicationNotesCommand.Add(stranger, application, "x")))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> list.execute(new ListApplicationNotesQuery(stranger, application)))
        .isInstanceOf(NotFoundException.class);
    // BR-ACCT-05: la postulación que uno mismo envió no existe para él.
    assertThatThrownBy(
            () -> manage.execute(new ManageApplicationNotesCommand.Add(recruiter, own, "x")))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(
            () ->
                manage.execute(
                    new ManageApplicationNotesCommand.Add(recruiter, UUID.randomUUID(), "x")))
        .isInstanceOf(NotFoundException.class);
    isRecruiter = false;
    assertThatThrownBy(
            () ->
                manage.execute(new ManageApplicationNotesCommand.Add(recruiter, application, "x")))
        .isInstanceOf(ForbiddenCapabilityException.class);
    assertThatThrownBy(() -> list.execute(new ListApplicationNotesQuery(recruiter, application)))
        .isInstanceOf(ForbiddenCapabilityException.class);
    assertThat(metrics).contains("not_found", "forbidden");
  }

  @Test
  void erasingCountsAnOutcomeAndIsIdempotent() {
    var erase =
        new EraseApplicationNotesService(
            notes, (u, o) -> metrics.add(o), Clock.fixed(NOW, ZoneOffset.UTC));
    var candidate = new AccountId(UUID.randomUUID());

    erase.execute(candidate);
    erase.execute(candidate);

    assertThat(notes.erasedFor).containsExactly(candidate, candidate);
    assertThat(metrics).containsExactly("erased", "nothing");
  }

  // Saltos de línea y tabuladores son parte de escribir una nota; los demás controles no.
  @Test
  void lineBreaksAndTabsAreAllowedInANoteAndAnOwnApplicationHasNoNotesForYou() {
    UUID application = applied();

    assertThat(
            manage.execute(
                new ManageApplicationNotesCommand.Add(
                    recruiter, application, "uno\ndos\r\n\ttres")))
        .singleElement()
        .extracting(ApplicationNote::body)
        .isEqualTo("uno\ndos\r\n\ttres");
    UUID own =
        applications
            .put(
                Application.submit(
                    new ApplicationId(UUID.randomUUID()),
                    UUID.randomUUID(),
                    recruiter,
                    job,
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    NOW))
            .id()
            .value();
    assertThatThrownBy(() -> list.execute(new ListApplicationNotesQuery(recruiter, own)))
        .isInstanceOf(NotFoundException.class);
  }
}
