package com.usac.jobseeker.matching.infrastructure.adapter.in.questionlink;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.matching.application.usecase.suggestprofilefields.SuggestProfileFieldsQuery;
import com.usac.jobseeker.matching.application.usecase.suggestprofilefields.SuggestProfileFieldsResult;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** BR-APPQ-04: el adaptador solo traduce el resultado del caso de uso al puerto de `job`. */
class QuestionFieldSuggestionTest {

  private final List<SuggestProfileFieldsQuery> asked = new ArrayList<>();

  @Test
  void anAvailableResultBecomesSuggestionsInTheSameOrder() {
    var adapter =
        new QuestionFieldSuggestion(
            query -> {
              asked.add(query);
              return new SuggestProfileFieldsResult(
                  true,
                  List.of(
                      new SuggestProfileFieldsResult.Nearest("YEARS_OF_EXPERIENCE", 0.8),
                      new SuggestProfileFieldsResult.Nearest("SKILL", 0.5)));
            });

    var suggestions = adapter.suggest("¿Cuántos años de experiencia tienes?");

    assertThat(asked)
        .singleElement()
        .extracting(SuggestProfileFieldsQuery::text)
        .isEqualTo("¿Cuántos años de experiencia tienes?");
    assertThat(suggestions).isPresent();
    assertThat(suggestions.get())
        .extracting(s -> s.field() + ":" + s.similarity())
        .containsExactly("YEARS_OF_EXPERIENCE:0.8", "SKILL:0.5");
  }

  @Test
  void withoutTheModelThereIsNoSuggestionAndNothingIsInvented() {
    var adapter =
        new QuestionFieldSuggestion(query -> new SuggestProfileFieldsResult(false, List.of()));

    assertThat(adapter.suggest("¿Algo?")).isEmpty();
  }

  @Test
  void itNeedsTheUseCase() {
    assertThatThrownBy(() -> new QuestionFieldSuggestion(null))
        .isInstanceOf(NullPointerException.class);
  }
}
