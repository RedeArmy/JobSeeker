package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.usecase.listapplicationnotes.ListApplicationNotesQuery;
import com.usac.jobseeker.ats.application.usecase.manageapplicationnotes.ManageApplicationNotesCommand;
import com.usac.jobseeker.ats.domain.model.ApplicationNote;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

/** Las notas internas por la API y por la pantalla: el reclutador sale del token. */
class ApplicationNotesControllersTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final AccountId who = new AccountId(caller);
  private final UUID application = UUID.randomUUID();
  private final UUID noteId = UUID.randomUUID();
  private final List<Object> received = new ArrayList<>();
  private RuntimeException failure;
  private boolean erased;

  private List<ApplicationNote> current() {
    return List.of(
        new ApplicationNote(
            noteId, application, who, erased ? "" : "mía", Instant.EPOCH, Instant.EPOCH, erased),
        new ApplicationNote(
            UUID.randomUUID(),
            application,
            new AccountId(UUID.randomUUID()),
            "ajena",
            Instant.EPOCH,
            Instant.EPOCH,
            false));
  }

  private final ApplicationNotesController api =
      new ApplicationNotesController(
          command -> {
            received.add(command);
            return current();
          },
          query -> {
            received.add(query);
            return current();
          });

  private final ApplicationNotesScreenController screen =
      new ApplicationNotesScreenController(
          command -> {
            received.add(command);
            if (failure != null) {
              throw failure;
            }
            return current();
          },
          query -> {
            received.add(query);
            return current();
          });

  @Test
  void theApiMarksWhichNotesAreMineAndSendsTheCallerFromTheToken() {
    var items = api.notes(principal, application.toString());

    assertThat(items)
        .extracting(ApplicationNotesController.Item::mine)
        .containsExactly(true, false);
    api.add(principal, application.toString(), new ApplicationNotesController.Body("x"));
    api.edit(
        principal,
        application.toString(),
        noteId.toString(),
        new ApplicationNotesController.Body("y"));
    api.remove(principal, application.toString(), noteId.toString());
    assertThat(received)
        .containsExactly(
            new ListApplicationNotesQuery(who, application),
            new ManageApplicationNotesCommand.Add(who, application, "x"),
            new ManageApplicationNotesCommand.Edit(who, application, noteId, "y"),
            new ManageApplicationNotesCommand.Remove(who, application, noteId));
    assertThatThrownBy(() -> api.notes(principal, "no-uuid")).isInstanceOf(NotFoundException.class);
  }

  @Test
  void theScreenShowsMyNotesAsEditableAndErasedOnesWithoutText() {
    var model = new ExtendedModelMap();
    assertThat(screen.notes(principal, application.toString(), model))
        .isEqualTo("ats/notes :: section");

    @SuppressWarnings("unchecked")
    var shown = (List<ApplicationNotesScreenController.Shown>) model.get("notes");
    assertThat(shown)
        .extracting(ApplicationNotesScreenController.Shown::mine)
        .containsExactly(true, false);

    erased = true;
    var after = new ExtendedModelMap();
    screen.notes(principal, application.toString(), after);
    @SuppressWarnings("unchecked")
    var erasedShown = (List<ApplicationNotesScreenController.Shown>) after.get("notes");
    assertThat(erasedShown.get(0).body()).isEmpty();
    assertThat(erasedShown.get(0).erased()).isTrue();
  }

  @Test
  void theScreenAnswersEachChangeWithItsNoticeAndAnInvalidTextWithAnErrorInTheSameSection() {
    var model = new ExtendedModelMap();

    screen.add(principal, application.toString(), "x", model);
    assertThat(model).containsEntry("notice", "Nota añadida.");
    screen.edit(principal, application.toString(), noteId.toString(), "y", model);
    assertThat(model).containsEntry("notice", "Nota guardada.");
    screen.remove(principal, application.toString(), noteId.toString(), model);
    assertThat(model).containsEntry("notice", "Nota quitada.");

    failure = new ValidationFailedException(List.of(new FieldViolation("body", "REQUIRED")));
    var refused = new ExtendedModelMap();
    assertThat(screen.add(principal, application.toString(), " ", refused))
        .isEqualTo("ats/notes :: section");
    assertThat((String) refused.get("error")).contains("1 a 2 000");
    assertThat(refused.get("notice")).isNull();
    assertThatThrownBy(() -> screen.notes(principal, "x", model))
        .isInstanceOf(NotFoundException.class);
  }
}
