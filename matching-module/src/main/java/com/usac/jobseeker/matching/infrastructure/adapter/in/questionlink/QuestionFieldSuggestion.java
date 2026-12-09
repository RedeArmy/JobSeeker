package com.usac.jobseeker.matching.infrastructure.adapter.in.questionlink;

import com.usac.jobseeker.job.application.usecase.suggestquestionlink.QuestionFieldSuggestionPort;
import com.usac.jobseeker.matching.application.usecase.suggestprofilefields.SuggestProfileFieldsQuery;
import com.usac.jobseeker.matching.application.usecase.suggestprofilefields.SuggestProfileFieldsUseCase;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * La sugerencia del vínculo que `job` pide (BR-APPQ-04). Un fallo del modelo ya lo absorbe el caso
 * de uso; aquí solo se traduce el resultado.
 */
// Se registra por exploración, como JobSemanticRanking: la configuración no puede nombrar tipos de
// otro módulo (ARCH-04).
@Component
public class QuestionFieldSuggestion implements QuestionFieldSuggestionPort {

  private final SuggestProfileFieldsUseCase fields;

  public QuestionFieldSuggestion(SuggestProfileFieldsUseCase suggest) {
    this.fields = Objects.requireNonNull(suggest, "suggest");
  }

  @Override
  public Optional<List<Suggestion>> suggest(String prompt) {
    var result = fields.execute(new SuggestProfileFieldsQuery(prompt));
    return result.available()
        ? Optional.of(
            result.fields().stream().map(f -> new Suggestion(f.field(), f.similarity())).toList())
        : Optional.empty();
  }
}
