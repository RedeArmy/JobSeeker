package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.auth.application.usecase.getproductmetrics.ProductMetrics;
import com.usac.jobseeker.auth.application.usecase.getsurveystate.SurveyState;
import com.usac.jobseeker.auth.application.usecase.submitsurvey.SubmitSurveyCommand;
import com.usac.jobseeker.auth.domain.service.SurveyStatistics;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.InvalidStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import jakarta.servlet.http.HttpServletResponse;
import java.lang.reflect.Proxy;
import java.security.Principal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

/** Las pantallas de la encuesta y del tablero solo traducen. */
class MeasurementWebTest {

  private final UUID caller = UUID.randomUUID();
  private final Principal principal = caller::toString;
  private final List<SubmitSurveyCommand> sent = new ArrayList<>();
  private final List<UUID> dismissedBy = new ArrayList<>();
  private final List<Object> statuses = new ArrayList<>();
  private RuntimeException failure;

  private final HttpServletResponse response =
      (HttpServletResponse)
          Proxy.newProxyInstance(
              getClass().getClassLoader(),
              new Class<?>[] {HttpServletResponse.class},
              (proxy, method, args) -> {
                statuses.add(args[0]);
                return null;
              });

  private final SurveyScreenController survey =
      new SurveyScreenController(
          query -> SurveyState.DUE,
          command -> {
            if (failure != null) {
              throw failure;
            }
            sent.add(command);
          },
          command -> dismissedBy.add(command.account().value()));

  private static Map<String, String> form() {
    Map<String, String> form = new HashMap<>();
    for (int i = 1; i <= 10; i++) {
      form.put("q" + i, "4");
    }
    form.put("nps", "9");
    return form;
  }

  @Test
  void theFormIsReadInOrderAndWhatIsUnreadableCountsAsUnanswered() {
    var answers = form();
    answers.put("q3", "x");
    answers.remove("q4");

    assertThat(survey.answer(principal, answers, new ExtendedModelMap(), response))
        .isEqualTo("redirect:/app/survey");

    assertThat(sent.get(0).susAnswers()).containsExactly(4, 4, null, null, 4, 4, 4, 4, 4, 4);
    assertThat(sent.get(0).npsScore()).isEqualTo(9);
  }

  @Test
  void aRejectedFormKeepsWhatWasMarkedAndADoubleAnswerJustReturns() {
    failure = new ValidationFailedException(List.of(new FieldViolation("q1", "REQUIRED")));
    var model = new ExtendedModelMap();
    var answers = form();
    answers.remove("q1");

    assertThat(survey.answer(principal, answers, model, response)).isEqualTo("auth/survey");

    assertThat(statuses).containsExactly(422);
    assertThat(model).containsEntry("nps", 9).containsEntry("state", "DUE");
    @SuppressWarnings("unchecked")
    var questions = (List<SurveyScreenController.Question>) model.get("questions");
    assertThat(questions).hasSize(10);
    assertThat(questions.get(0).answer()).isNull();
    assertThat(questions.get(1).answer()).isEqualTo(4);

    failure = new InvalidStateException();
    assertThat(survey.answer(principal, form(), new ExtendedModelMap(), response))
        .isEqualTo("redirect:/app/survey");
    assertThat(survey.page(principal, model)).isEqualTo("auth/survey");
    assertThat(survey.dismissInvitation(principal)).isEqualTo("redirect:/app/home");
    assertThat(dismissedBy).containsExactly(caller);
  }

  @Test
  void theDashboardFormatsEveryFigureWithItsIntervalAndSaysWhenThereIsNoData() {
    var withData =
        new ProductMetrics.Segment(
            SurveyStatistics.proportion(18, 30),
            SurveyStatistics.mean(List.of(70.0, 80.0, 90.0)),
            SurveyStatistics.nps(List.of(10, 9, 6, 8)));
    var empty =
        new ProductMetrics.Segment(
            SurveyStatistics.proportion(0, 0),
            SurveyStatistics.mean(List.of()),
            SurveyStatistics.nps(List.of()));
    var found = new ProductMetrics(withData, empty, empty);
    var model = new ExtendedModelMap();

    assertThat(new ProductMetricsScreenController(query -> found).page(principal, model))
        .isEqualTo("auth/metrics");

    @SuppressWarnings("unchecked")
    var sections = (List<ProductMetricsScreenController.Section>) model.get("sections");
    assertThat(sections.get(0).rows())
        .extracting(
            ProductMetricsScreenController.Row::value, ProductMetricsScreenController.Row::n)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple("60 %", 30),
            org.assertj.core.groups.Tuple.tuple("80", 3),
            org.assertj.core.groups.Tuple.tuple("25", 4));
    assertThat(sections.get(0).rows().get(0).interval()).isEqualTo("42 % a 75 %");
    assertThat(sections.get(1).rows())
        .allSatisfy(
            r -> {
              assertThat(r.value()).isEqualTo("Sin datos");
              assertThat(r.interval()).isEqualTo("—");
            });
    assertThat(new ProductMetricsController(query -> found).productMetrics(principal))
        .isSameAs(found);
    assertThat(new ProductMetricsScreenController(query -> found).notFound())
        .isEqualTo("auth/metrics-not-found");
  }
}
