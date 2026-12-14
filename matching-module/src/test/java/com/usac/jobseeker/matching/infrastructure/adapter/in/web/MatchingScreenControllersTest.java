package com.usac.jobseeker.matching.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.SuggestionsDeniedException;
import com.usac.jobseeker.matching.application.usecase.explainscore.ExplainScoreResult;
import com.usac.jobseeker.matching.application.usecase.recordmatchfeedback.RecordMatchFeedbackCommand;
import com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob.SuggestionsResult;
import com.usac.jobseeker.matching.domain.model.AlgorithmVersion;
import com.usac.jobseeker.matching.domain.model.Availability;
import com.usac.jobseeker.matching.domain.model.CandidateProfileId;
import com.usac.jobseeker.matching.domain.model.CompatibilityScore;
import com.usac.jobseeker.matching.domain.model.DataStatus;
import com.usac.jobseeker.matching.domain.model.Dimension;
import com.usac.jobseeker.matching.domain.model.DimensionScore;
import com.usac.jobseeker.matching.domain.model.ScoreBreakdown;
import jakarta.servlet.http.HttpServletResponse;
import java.lang.reflect.Proxy;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

/** Las pantallas de compatibilidad solo traducen: qué se pinta en cada estado y con qué textos. */
class MatchingScreenControllersTest {

  private static final String HTMX = "true";

  private final UUID caller = UUID.randomUUID();
  private final String job = UUID.randomUUID().toString();
  private final Principal principal = caller::toString;

  private RuntimeException failure;
  private final List<RecordMatchFeedbackCommand> rated = new ArrayList<>();
  private ExplainScoreResult answer =
      new ExplainScoreResult(ExplainScoreResult.Status.OK, score(false), true);

  private final ScoreScreenController screen =
      new ScoreScreenController(
          query -> {
            if (failure != null) {
              throw failure;
            }
            return answer;
          },
          rated::add);

  private static CompatibilityScore score(boolean calibrated) {
    var compared =
        new DimensionScore(Dimension.SKILLS, DataStatus.AVAILABLE, 0.8, 0.7, "Cubre Java.");
    var missing =
        new DimensionScore(Dimension.SALARY, DataStatus.NOT_DECLARED, 0, 0, "Sin salario.");
    return new CompatibilityScore(
        73.4,
        new ScoreBreakdown(List.of(compared, missing), true, 0.8, 0.62, 0.3, 0.8),
        new AlgorithmVersion("1", "modelo", "a".repeat(64), "b".repeat(64)),
        calibrated);
  }

  @Test
  void theScoreIsShownWithItsBreakdownAndMarkedPreliminary() {
    var model = new ExtendedModelMap();

    assertThat(screen.score(principal, job, HTMX, null, model))
        .isEqualTo("matching/score :: panel");

    assertThat(model).containsEntry("state", "OK").containsEntry("updating", true);
    var view = (ScoreView) model.get("score");
    assertThat(view.overall()).isEqualTo("73 %");
    assertThat(view.preliminary()).isTrue();
    assertThat(view.semantic()).isEqualTo("62 %");
    assertThat(view.alpha()).isEqualTo("30 %");
    assertThat(view.completeness()).isEqualTo("80 %");
    assertThat(view.dimensions())
        .extracting(ScoreView.Row::name, ScoreView.Row::status, ScoreView.Row::score)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple("Habilidades", "Comparada", "80 %"),
            org.assertj.core.groups.Tuple.tuple("Salario", "No lo declaraste", "—"));
  }

  @Test
  void withoutHtmxItIsAFullPageAndAPendingScoreHasNoNumber() {
    answer = new ExplainScoreResult(ExplainScoreResult.Status.PENDING_EMBEDDING, null, true);
    var model = new ExtendedModelMap();

    assertThat(screen.score(principal, job, null, null, model)).isEqualTo("matching/score");

    assertThat(model).containsEntry("state", "PENDING_EMBEDDING").doesNotContainKey("score");
  }

  @Test
  void aMissingProfileIsExplained() {
    failure = new InvalidStateException();
    var model = new ExtendedModelMap();

    assertThat(screen.score(principal, job, HTMX, null, model))
        .isEqualTo("matching/score :: panel");

    assertThat(model).containsEntry("state", "NO_PROFILE");
  }

  @Test
  void whoHasNoScoreToSeeGetsAnEmptySlotInThePostingAndTheErrorOnTheFullPage() {
    for (RuntimeException denied :
        List.of(new ForbiddenCapabilityException(), new NotFoundException())) {
      failure = denied;
      var model = new ExtendedModelMap();
      assertThat(screen.score(principal, job, HTMX, null, model))
          .isEqualTo("matching/score :: panel");
      // Sin estado, la plantilla pinta el hueco vacío.
      assertThat(model).doesNotContainKeys("state", "score");
      assertThatThrownBy(() -> screen.score(principal, job, null, null, new ExtendedModelMap()))
          .isSameAs(denied);
    }
    assertThatThrownBy(() -> screen.score(principal, "x", null, null, new ExtendedModelMap()))
        .isInstanceOf(NotFoundException.class);
    assertThat(screen.notFound()).isEqualTo("matching/not-found");
    assertThat(screen.forbidden()).isEqualTo("matching/forbidden");
  }

  @Test
  void aRefusalSaysWhyAndOnlyTheQuotaAsksToRetryLater() {
    var controller =
        new SuggestionsScreenController(
            query -> null,
            rated::add,
            SuggestionsControllerTest.identities(false, java.util.Map.of()),
            SuggestionsControllerTest.properties());
    var statuses = new ArrayList<Object>();
    var response =
        (HttpServletResponse)
            Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class<?>[] {HttpServletResponse.class},
                (proxy, method, args) -> {
                  statuses.add(args[0]);
                  return null;
                });

    for (var reason : SuggestionsDeniedException.Reason.values()) {
      var model = new ExtendedModelMap();
      assertThat(controller.denied(new SuggestionsDeniedException(reason), model, response))
          .isEqualTo("matching/denied");
      assertThat(model).containsEntry("reason", reason.name());
    }

    assertThat(statuses).containsExactly(403, 403, 429);
    assertThat(controller.notPublished()).isEqualTo("matching/not-published");
    assertThat(controller.notFound()).isEqualTo("matching/not-found");
    assertThat(controller.forbidden()).isEqualTo("matching/forbidden");
    assertThatThrownBy(() -> controller.suggestions(principal, "x", null, new ExtendedModelMap()))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void theSuggestionsAreRankedMaskedCardsWithOnlyTheOpaqueProfileId() {
    var profile = new CandidateProfileId(UUID.randomUUID());
    var controller =
        new SuggestionsScreenController(
            query ->
                new SuggestionsResult(
                    SuggestionsResult.Status.OK,
                    List.of(
                        SuggestionsControllerTest.suggested(
                            profile, 78.4, Availability.ACTIVELY_LOOKING)),
                    7,
                    score(false).version(),
                    false),
            rated::add,
            SuggestionsControllerTest.identities(false, java.util.Map.of()),
            SuggestionsControllerTest.properties());
    var model = new ExtendedModelMap();

    assertThat(controller.suggestions(principal, job, "sent", model))
        .isEqualTo("matching/suggestions");

    assertThat(model).containsEntry("remaining", 7).containsEntry("preliminary", true);
    assertThat((String) model.get("contactMessage")).startsWith("Solicitud enviada");
    @SuppressWarnings("unchecked")
    var cards = (List<SuggestionsScreenController.Card>) model.get("candidates");
    assertThat(cards)
        .singleElement()
        .satisfies(
            c -> {
              assertThat(c.rank()).isEqualTo(1);
              assertThat(c.experience()).isEqualTo("4.5 años de experiencia");
              assertThat(c.education()).isEqualTo("Licenciatura o grado");
              assertThat(c.availability()).isEqualTo("Buscando activamente");
              assertThat(c.score().overall()).isEqualTo("78 %");
              // BR-VIS-12: solo el identificador opaco del perfil, el mismo que da la API, para
              // poder pedir contacto; nunca la cuenta ni el nombre.
              assertThat(c.profileId()).isEqualTo(profile.toString());
            });
  }

  @Test
  void anUnsetAvailabilityAndAMissingEducationAreNotPainted() {
    assertThat(MatchingLabels.availability(Availability.UNSET)).isNull();
    assertThat(MatchingLabels.availability(Availability.ACTIVELY_LOOKING))
        .isEqualTo("Buscando activamente");
    assertThat(MatchingLabels.availability(Availability.OPEN)).isEqualTo("Abierto a oportunidades");
    assertThat(MatchingLabels.availability(Availability.UNAVAILABLE)).isEqualTo("No disponible");
    assertThat(MatchingLabels.education(null)).isNull();
    assertThat(MatchingLabels.education("MASTERS")).isEqualTo("Maestría");
    assertThat(MatchingLabels.status(DataStatus.NOT_DECLARED, false))
        .isEqualTo("El candidato no lo declaró");
  }

  @Test
  void everyUnmetRuleTypeHasItsNameAndAnUnknownOneShowsAsIs() {
    assertThat(
            java.util.stream.Stream.of(
                    "COUNTRY_OF_RESIDENCE",
                    "WORK_AUTHORIZATION",
                    "ACADEMIC_LEVEL",
                    "YEARS_OF_EXPERIENCE",
                    "MODALITY",
                    "AVAILABILITY_SCHEDULE",
                    "LANGUAGE_PROFICIENCY",
                    "RELOCATION_WILLINGNESS",
                    "SALARY_EXPECTATION",
                    "NUEVA")
                .map(MatchingLabels::eligibilityRule))
        .containsExactly(
            "País de residencia",
            "Autorización de trabajo",
            "Formación terminada",
            "Años de experiencia",
            "Modalidad",
            "Jornada",
            "Idioma",
            "Disposición a reubicarse",
            "Expectativa salarial",
            "NUEVA");
  }

  // ---- BR-MATCH-11: valorar el puntaje desde las pantallas ----

  @Test
  void theCandidateRatesTheirScoreAndComesBackToItWithTheResult() {
    assertThat(screen.rate(principal, job, "NOT_USEFUL", "SKILLS"))
        .isEqualTo("redirect:/app/jobs/" + job + "/score?feedback=saved");

    assertThat(rated)
        .singleElement()
        .satisfies(
            c -> {
              assertThat(c.asRecruiter()).isFalse();
              assertThat(c.candidateProfileId()).isNull();
              assertThat(c.verdict()).isEqualTo("NOT_USEFUL");
              assertThat(c.reason()).isEqualTo("SKILLS");
            });
    var model = new ExtendedModelMap();
    screen.score(principal, job, null, "saved", model);
    assertThat((String) model.get("feedbackMessage")).startsWith("Gracias");
  }

  @Test
  void anIncompleteRatingIsToldInsteadOfFailing() {
    var failing =
        new ScoreScreenController(
            query -> answer,
            command -> {
              throw new com.usac.jobseeker.common.domain.error.ValidationFailedException(
                  List.of(
                      new com.usac.jobseeker.common.domain.error.FieldViolation(
                          "reason", "REQUIRED")));
            });

    assertThat(failing.rate(principal, job, "NOT_USEFUL", null))
        .isEqualTo("redirect:/app/jobs/" + job + "/score?feedback=incomplete");
  }

  @Test
  void theRecruiterRatesASuggestionByItsOpaqueIdAndGoesBackToTheList() {
    var controller =
        new SuggestionsScreenController(
            query -> null,
            rated::add,
            SuggestionsControllerTest.identities(false, java.util.Map.of()),
            SuggestionsControllerTest.properties());
    String profile = UUID.randomUUID().toString();

    assertThat(controller.rate(principal, job, profile, "USEFUL", ""))
        .isEqualTo("redirect:/app/jobs/" + job + "/suggestions?contact=rated");
    assertThat(rated)
        .singleElement()
        .satisfies(
            c -> {
              assertThat(c.asRecruiter()).isTrue();
              assertThat(c.candidateProfileId()).hasToString(profile);
            });
  }
}
