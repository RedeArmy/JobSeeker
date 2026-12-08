package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.usecase.answerfollowup.AnswerFollowUpCommand;
import com.usac.jobseeker.ats.application.usecase.grantdirectinvitation.GrantDirectInvitationCommand;
import com.usac.jobseeker.ats.application.usecase.grantdirectinvitation.GrantedInvitation;
import com.usac.jobseeker.ats.application.usecase.listfollowups.FollowUpView;
import com.usac.jobseeker.ats.application.usecase.listfollowups.ListFollowUpsQuery;
import com.usac.jobseeker.ats.application.usecase.requestfollowup.RequestFollowUpCommand;
import com.usac.jobseeker.ats.domain.model.FollowUpQuestionType;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.ui.ExtendedModelMap;

/** La API y la pantalla de solicitudes de información solo traducen (BR-FUP-01 a 05). */
class FollowUpControllersTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final UUID application = UUID.randomUUID();
  private final List<RequestFollowUpCommand> requested = new ArrayList<>();
  private final List<AnswerFollowUpCommand> answered = new ArrayList<>();
  private final List<ListFollowUpsQuery> listed = new ArrayList<>();
  private final Instant asked = Instant.parse("2026-12-04T15:00:00Z");
  private List<FollowUpView> views = List.of();

  private final FollowUpController api =
      new FollowUpController(
          command -> {
            requested.add(command);
            return UUID.randomUUID();
          },
          answered::add,
          query -> {
            listed.add(query);
            return views;
          });

  private final FollowUpScreenController screen =
      new FollowUpScreenController(
          command -> {
            requested.add(command);
            return UUID.randomUUID();
          },
          query -> {
            listed.add(query);
            return views;
          });

  @Test
  void theApiPassesTheQuestionsThroughAndKeepsANullOneForTheDomainToReject() {
    var body =
        new FollowUpController.NewFollowUp(
            Arrays.asList(
                new FollowUpController.Question(
                    "¿Cuándo empiezas?", FollowUpQuestionType.TEXT, true, null),
                null));

    assertThat(api.requestFollowUp(principal, application, body).id()).isNotNull();
    assertThat(api.requestFollowUp(principal, application, null).id()).isNotNull();

    assertThat(requested.get(0).recruiter()).isEqualTo(new AccountId(caller));
    assertThat(requested.get(0).items()).hasSize(2);
    assertThat(requested.get(0).items().get(0).prompt()).isEqualTo("¿Cuándo empiezas?");
    assertThat(requested.get(0).items().get(1)).isNull();
    assertThat(requested.get(1).items()).isEmpty();
  }

  @Test
  void theApiListsForTheCaller() {
    views = List.of(view("PENDING", List.of()));
    assertThat(api.followUps(principal, application)).isEqualTo(views);
    assertThat(listed)
        .singleElement()
        .isEqualTo(new ListFollowUpsQuery(new AccountId(caller), application));
  }

  @Test
  void theApiAnswersByPositionAndRejectsAMissingOrRepeatedPosition() {
    UUID followUp = UUID.randomUUID();
    api.answer(
        principal,
        followUp,
        new FollowUpController.Answers(
            List.of(
                new FollowUpController.Answer(0, List.of("true")),
                new FollowUpController.Answer(1, null))));
    api.answer(principal, followUp, null);

    assertThat(answered.get(0).answers())
        .containsEntry(0, List.of("true"))
        .containsEntry(1, List.of());
    assertThat(answered.get(1).answers()).isEmpty();

    var repeated =
        new FollowUpController.Answers(
            List.of(
                new FollowUpController.Answer(0, List.of("a")),
                new FollowUpController.Answer(0, List.of("b"))));
    var noPosition =
        new FollowUpController.Answers(List.of(new FollowUpController.Answer(null, List.of())));
    var nullAnswer =
        new FollowUpController.Answers(Arrays.asList((FollowUpController.Answer) null));
    for (var invalid : List.of(repeated, noPosition, nullAnswer)) {
      assertThatThrownBy(() -> api.answer(principal, followUp, invalid))
          .isInstanceOf(ValidationFailedException.class);
    }
    assertThat(answered).hasSize(2);
  }

  @Test
  void theScreenShowsReadableAnswersAndWhetherThePendingLimitIsReached() {
    views =
        List.of(
            view("PENDING", List.of()),
            view("ANSWERED", List.of("true")),
            view("PENDING", List.of()),
            view("PENDING", List.of()));
    var model = new ExtendedModelMap();

    assertThat(screen.followUps(principal, application.toString(), model))
        .isEqualTo("ats/follow-ups :: section");
    assertThat(model)
        .containsEntry("applicationId", application)
        .containsEntry("pendingFull", true);
    @SuppressWarnings("unchecked")
    var shown = (List<FollowUpScreenController.Shown>) model.get("followUps");
    assertThat(shown)
        .extracting(FollowUpScreenController.Shown::status)
        .containsExactly("Pendiente", "Respondida", "Pendiente", "Pendiente");
    assertThat(shown.get(1).lines())
        .containsExactly(new FollowUpScreenController.Line("¿Aceptas?", "Sí"));
  }

  @Test
  void answersReadAsWords() {
    assertThat(FollowUpScreenController.answer(item("YES_NO", List.of()))).isEqualTo("—");
    assertThat(FollowUpScreenController.answer(item("YES_NO", List.of("false")))).isEqualTo("No");
    assertThat(FollowUpScreenController.answer(item("MULTIPLE_CHOICE", List.of("a", "b"))))
        .isEqualTo("a, b");
  }

  @Test
  void theScreenBuildsDraftsFromTheFormRowsAndSkipsEmptyOnes() {
    var model = new ExtendedModelMap();
    String result =
        screen.requestFollowUp(
            principal,
            application.toString(),
            Arrays.asList("¿Inglés?", " ", "¿Cuál?", "¿Otra?"),
            List.of("YES_NO", "TEXT", "SINGLE_CHOICE", "NOPE"),
            List.of("", "", "Java, Go", "x"),
            List.of("true"),
            model);

    assertThat(result).isEqualTo("ats/follow-ups :: section");
    assertThat((String) model.get("notice")).contains("Solicitud enviada");
    var items = requested.get(0).items();
    assertThat(items).hasSize(3);
    assertThat(items.get(0).required()).isTrue();
    assertThat(items.get(0).type()).isEqualTo(FollowUpQuestionType.YES_NO);
    assertThat(items.get(1).options()).containsExactly("Java", "Go");
    assertThat(items.get(1).required()).isFalse();
    assertThat(items.get(2).type()).isNull();

    screen.requestFollowUp(principal, application.toString(), null, null, null, null, model);
    assertThat(requested.get(1).items()).isEmpty();
  }

  @Test
  void theScreenTreatsAnUnknownIdAsMissingAndExplainsItsErrors() {
    var model = new ExtendedModelMap();
    assertThatThrownBy(() -> screen.followUps(principal, "no-es-uuid", model))
        .isInstanceOf(NotFoundException.class);

    var tooMany = new ValidationFailedException(List.of(new FieldViolation("pending", "TOO_MANY")));
    assertThat(screen.invalid(tooMany, model)).isEqualTo("ats/follow-ups :: errors");
    assertThat(model.get("errors").toString()).contains("tres solicitudes");

    var badQuestion =
        new ValidationFailedException(List.of(new FieldViolation("items[0].prompt", "REQUIRED")));
    screen.invalid(badQuestion, model);
    assertThat(model.get("errors").toString()).contains("Revisa las preguntas");

    screen.finished(model);
    assertThat(model.get("errors").toString()).contains("ya terminó");
    assertThat(screen.notFound()).isEqualTo("ats/not-found");
    assertThat(screen.forbidden()).isEqualTo("ats/forbidden");
  }

  @Test
  void aDirectInvitationNeedsTheProfileAndAnswersCreatedOnlyTheFirstTime() {
    List<GrantDirectInvitationCommand> granted = new ArrayList<>();
    UUID invitation = UUID.randomUUID();
    boolean[] created = {true};
    var invitations =
        new DirectInvitationController(
            command -> {
              granted.add(command);
              return new GrantedInvitation(invitation, created[0]);
            });
    UUID job = UUID.randomUUID();
    UUID profile = UUID.randomUUID();

    var first = invitations.invite(principal, job, new DirectInvitationController.Body(profile));
    created[0] = false;
    var again = invitations.invite(principal, job, new DirectInvitationController.Body(profile));

    assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(again.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(again.getBody()).isEqualTo(new DirectInvitationController.Granted(invitation));
    assertThat(granted.get(0))
        .isEqualTo(new GrantDirectInvitationCommand(new AccountId(caller), job, profile));

    var empty = new DirectInvitationController.Body(null);
    assertThatThrownBy(() -> invitations.invite(principal, job, empty))
        .isInstanceOf(ValidationFailedException.class);
    assertThatThrownBy(() -> invitations.invite(principal, job, null))
        .isInstanceOf(ValidationFailedException.class);
    assertThat(granted).hasSize(2);
  }

  private FollowUpView view(String status, List<String> answer) {
    return new FollowUpView(
        UUID.randomUUID(),
        status,
        asked,
        answer.isEmpty() ? null : asked.plusSeconds(3600),
        List.of(new FollowUpView.Item(0, "¿Aceptas?", "YES_NO", true, List.of(), answer)));
  }

  private static FollowUpView.Item item(String type, List<String> answer) {
    return new FollowUpView.Item(0, "¿Pregunta?", type, false, List.of(), answer);
  }
}
