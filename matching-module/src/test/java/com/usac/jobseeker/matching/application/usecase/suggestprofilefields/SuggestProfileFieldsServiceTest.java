package com.usac.jobseeker.matching.application.usecase.suggestprofilefields;

import static org.assertj.core.api.Assertions.assertThat;

import com.usac.jobseeker.matching.application.usecase.embedentity.EmbeddingClientPort;
import com.usac.jobseeker.matching.application.usecase.embedentity.EmbeddingUnavailableException;
import com.usac.jobseeker.matching.domain.model.EmbeddableText;
import com.usac.jobseeker.matching.domain.model.EmbeddingVector;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * La sugerencia del vínculo de una pregunta (BR-APPQ-04): nunca depende de que el modelo responda.
 */
class SuggestProfileFieldsServiceTest {

  private final List<String> sent = new ArrayList<>();
  private final List<String> outcomes = new ArrayList<>();
  private Instant now = Instant.parse("2026-12-08T10:00:00Z");
  private boolean down;

  // Un modelo de juguete: cada texto apunta a un eje según la palabra que contenga.
  private final EmbeddingClientPort model =
      new EmbeddingClientPort() {
        @Override
        public String model() {
          return "modelo";
        }

        @Override
        public Embedded embed(EmbeddableText text) {
          if (down) {
            throw new EmbeddingUnavailableException("sin modelo", null);
          }
          sent.add(text.value());
          String t = text.value();
          float years = t.contains("años") ? 1f : 0f;
          float salary = t.contains("salario") ? 1f : 0f;
          float country = t.contains("país") ? 1f : 0f;
          return new Embedded(EmbeddingVector.of(years, salary, country, 0.1f), "modelo", false);
        }
      };

  private final SuggestProfileFieldsService service =
      new SuggestProfileFieldsService(
          model,
          new ProfileFieldDescriptions(
              Map.of(
                  "YEARS_OF_EXPERIENCE", List.of("años de experiencia", "work experience años"),
                  "SALARY_EXPECTATION", List.of("salario esperado"),
                  "COUNTRY_OF_RESIDENCE", List.of("país donde vives"))),
          new QuestionLinkPolicy(2, 0.5, 1, Duration.ofSeconds(30), "Query: "),
          (useCase, outcome) -> outcomes.add(outcome),
          new Clock() {
            @Override
            public ZoneOffset getZone() {
              return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
              return this;
            }

            @Override
            public Instant instant() {
              return now;
            }
          });

  @Test
  void theClosestFieldsAboveTheThresholdComeFirst() {
    var result = service.execute(new SuggestProfileFieldsQuery("¿Cuántos años y qué salario?"));

    assertThat(result.available()).isTrue();
    assertThat(result.fields())
        .extracting(SuggestProfileFieldsResult.Nearest::field)
        .containsExactlyInAnyOrder("YEARS_OF_EXPERIENCE", "SALARY_EXPECTATION");
    assertThat(result.fields().get(0).similarity())
        .isGreaterThanOrEqualTo(result.fields().get(1).similarity());
    // La pregunta lleva la instrucción de consulta; las descripciones van sin ella.
    assertThat(sent).contains("Query: ¿Cuántos años y qué salario?", "salario esperado");
  }

  // Las descripciones se calculan una sola vez por modelo.
  @Test
  void theDescriptionsAreEmbeddedOnce() {
    service.execute(new SuggestProfileFieldsQuery("¿En qué país vives?"));
    sent.clear();

    var result = service.execute(new SuggestProfileFieldsQuery("¿En qué país vives?"));

    assertThat(sent).containsExactly("Query: ¿En qué país vives?");
    assertThat(result.fields())
        .extracting(SuggestProfileFieldsResult.Nearest::field)
        .containsExactly("COUNTRY_OF_RESIDENCE");
  }

  @Test
  void nothingCloseEnoughIsAnEmptyButAvailableAnswer() {
    var result = service.execute(new SuggestProfileFieldsQuery("¿Por qué te interesa?"));

    assertThat(result.available()).isTrue();
    assertThat(result.fields()).isEmpty();
    assertThat(outcomes).containsExactly("none");
  }

  @Test
  void withoutTheModelItWaitsBeforeTryingAgain() {
    down = true;
    assertThat(service.execute(new SuggestProfileFieldsQuery("¿Cuántos años?")).available())
        .isFalse();

    down = false;
    assertThat(service.execute(new SuggestProfileFieldsQuery("¿Cuántos años?")).available())
        .isFalse();
    assertThat(sent).isEmpty();

    now = now.plusSeconds(31);
    assertThat(service.execute(new SuggestProfileFieldsQuery("¿Cuántos años?")).available())
        .isTrue();
    assertThat(outcomes).containsExactly("unavailable", "cooling_down", "ok");
  }
}
