package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.ats.application.usecase.answerfollowup.AnswerFollowUpCommand;
import com.usac.jobseeker.ats.application.usecase.listfollowups.FollowUpView;
import com.usac.jobseeker.ats.application.usecase.listfollowups.ListFollowUpsQuery;
import com.usac.jobseeker.common.domain.error.ApplicationNotEligibleException;
import com.usac.jobseeker.common.domain.error.ApplicationNotEligibleException.UnmetRule;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.util.LinkedMultiValueMap;

/** El candidato lee y responde lo que le piden (BR-FUP-04 y 05); la pantalla solo traduce. */
class FollowUpAnswerScreenControllerTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final UUID application = UUID.randomUUID();
  private final UUID followUp = UUID.randomUUID();
  private final UUID answeredFollowUp = UUID.randomUUID();
  private final List<ListFollowUpsQuery> listed = new ArrayList<>();
  private final List<AnswerFollowUpCommand> answered = new ArrayList<>();
  private final FollowUpView.Item item =
      new FollowUpView.Item(0, "¿Inglés?", "YES_NO", true, List.of(), List.of());

  private final FollowUpAnswerScreenController screen =
      new FollowUpAnswerScreenController(
          query -> {
            listed.add(query);
            return List.of(
                new FollowUpView(
                    followUp,
                    "PENDING",
                    Instant.parse("2026-12-04T15:00:00Z"),
                    null,
                    List.of(item)),
                new FollowUpView(
                    answeredFollowUp,
                    "ANSWERED",
                    Instant.parse("2026-12-01T15:00:00Z"),
                    Instant.parse("2026-12-02T15:00:00Z"),
                    List.of(item)));
          },
          answered::add,
          command -> {
            throw new UnsupportedOperationException("no se sube nada");
          });

  @Test
  void itShowsWhichRequestsArePendingForTheCaller() {
    var model = new ExtendedModelMap();
    assertThat(screen.followUps(principal, application.toString(), model))
        .isEqualTo("tracker/follow-ups :: section");

    assertThat(listed).containsExactly(new ListFollowUpsQuery(new AccountId(caller), application));
    assertThat(model)
        .containsEntry("applicationId", application)
        .containsEntry(
            "followUps",
            List.of(
                new FollowUpAnswerScreenController.Shown(
                    followUp, true, "2026-12-04", List.of(item)),
                new FollowUpAnswerScreenController.Shown(
                    answeredFollowUp, false, "2026-12-01", List.of(item))));
  }

  @Test
  void itAnswersByPositionAndIgnoresOtherFields() {
    var form = new LinkedMultiValueMap<String, String>();
    form.add("answer-0", "true");
    form.add("answer-1", "Java");
    form.add("answer-1", "Go");
    form.add("_csrf", "token");
    var model = new ExtendedModelMap();

    assertThat(
            screen.answer(
                principal, application.toString(), followUp.toString(), form, null, model))
        .isEqualTo("tracker/follow-ups :: section");

    assertThat(answered)
        .singleElement()
        .satisfies(
            c -> {
              assertThat(c.followUpId()).isEqualTo(followUp);
              assertThat(c.answers())
                  .containsEntry(0, List.of("true"))
                  .containsEntry(1, List.of("Java", "Go"))
                  .hasSize(2);
            });
    assertThat(model).containsEntry("notice", "Respuesta enviada. Gracias.");
  }

  @Test
  void aBadPositionOrIdIsMissingAndErrorsAreExplained() {
    var form = new LinkedMultiValueMap<String, String>();
    form.add("answer-x", "true");
    var model = new ExtendedModelMap();
    String app = application.toString();
    String id = followUp.toString();
    assertThatThrownBy(() -> screen.answer(principal, app, id, form, null, model))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> screen.followUps(principal, "no-es-uuid", model))
        .isInstanceOf(NotFoundException.class);
    assertThat(answered).isEmpty();

    assertThat(screen.invalid(model)).isEqualTo("tracker/follow-ups :: errors");
    assertThat(model.get("errors").toString()).contains("Revisa tus respuestas");
    screen.already(model);
    assertThat(model.get("errors").toString()).contains("Ya respondiste");
    assertThat(screen.notFound()).isEqualTo("tracker/not-found");
  }

  @Test
  void eachUnmetRuleSaysWhatToCompleteAndWhere() {
    assertThat(EligibilityMessages.describe(new UnmetRule("MODALITY", "MISSING_DATA")))
        .isEqualTo("Completa la modalidad de trabajo que buscas.");
    assertThat(EligibilityMessages.describe(new UnmetRule("SALARY_EXPECTATION", "NOT_COMPARABLE")))
        .contains("otra moneda");
    assertThat(EligibilityMessages.describe(new UnmetRule("OTRO", "NOT_MET")))
        .isEqualTo("La vacante pide algo distinto en un dato de tu perfil.");
    assertThat(EligibilityMessages.where(new UnmetRule("YEARS_OF_EXPERIENCE", "NOT_MET")))
        .isEqualTo("/app/profile");
    assertThat(EligibilityMessages.where(new UnmetRule("ACADEMIC_LEVEL", "NOT_MET")))
        .isEqualTo("/app/profile");
    assertThat(EligibilityMessages.where(new UnmetRule("COUNTRY_OF_RESIDENCE", "NOT_MET")))
        .isEqualTo("/app/candidate-profile");
  }

  @Test
  void applyingWhileNotEligibleListsTheRulesWithTheirLinks() {
    var apply =
        new ApplyScreenController(
            command -> null,
            query -> null,
            candidate -> List.of(),
            command -> null,
            command -> null);
    var model = new ExtendedModelMap();
    var denied =
        new ApplicationNotEligibleException(
            List.of(new UnmetRule("ACADEMIC_LEVEL", "MISSING_DATA")));

    assertThat(apply.notEligible(denied, model)).isEqualTo("tracker/apply :: errors");
    assertThat(model)
        .containsEntry(
            "links",
            List.of(
                new ApplyScreenController.Link(
                    "Completa tu formación terminada.", "/app/profile")));
  }
}
