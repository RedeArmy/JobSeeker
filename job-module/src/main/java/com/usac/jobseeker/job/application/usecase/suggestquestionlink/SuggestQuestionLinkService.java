package com.usac.jobseeker.job.application.usecase.suggestquestionlink;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.rules.FormatRules;
import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.domain.model.ApplicationQuestions;
import com.usac.jobseeker.job.domain.model.ProfileField;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public class SuggestQuestionLinkService implements SuggestQuestionLinkUseCase {

  private static final String USE_CASE = "suggest_question_link";
  private static final Set<String> FIELDS =
      Arrays.stream(ProfileField.values()).map(Enum::name).collect(Collectors.toSet());

  private final QuestionFieldSuggestionPort suggestions;
  private final JobChange change;
  private final FeatureFlagsPort flags;
  private final UseCaseMetricsPort metrics;

  public SuggestQuestionLinkService(
      QuestionFieldSuggestionPort suggestions,
      JobChange change,
      FeatureFlagsPort flags,
      UseCaseMetricsPort metrics) {
    this.suggestions = Objects.requireNonNull(suggestions, "suggestions");
    this.change = Objects.requireNonNull(change, "change");
    this.flags = Objects.requireNonNull(flags, "flags");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  // Sin transacción: no lee ni escribe la base, solo pregunta al modelo.
  @Override
  public QuestionLinkSuggestions execute(SuggestQuestionLinkCommand command) {
    change.requireRecruiter(USE_CASE, command.recruiter());
    if (!flags.isEnabledFor(FeatureFlags.APPLICATION_QUESTIONS, command.recruiter())) {
      throw change.failed(USE_CASE, "not_found", new NotFoundException());
    }
    List<FieldViolation> violations = new ArrayList<>();
    String prompt =
        FormatRules.multiLine(
            "prompt", command.prompt(), ApplicationQuestions.MAX_PROMPT, true, violations);
    if (!violations.isEmpty()) {
      throw change.failed(USE_CASE, "invalid", new ValidationFailedException(violations));
    }
    Optional<List<QuestionFieldSuggestionPort.Suggestion>> found = suggestions.suggest(prompt);
    if (found.isEmpty()) {
      metrics.count(USE_CASE, "unavailable");
      return new QuestionLinkSuggestions(false, List.of());
    }
    // Un nombre que `job` no conoce (un recurso de `matching` más nuevo) se ignora, no rompe.
    List<QuestionLinkSuggestions.Suggested> known =
        found.get().stream()
            .filter(s -> FIELDS.contains(s.field()))
            .map(
                s ->
                    new QuestionLinkSuggestions.Suggested(
                        ProfileField.valueOf(s.field()), s.similarity()))
            .toList();
    metrics.count(USE_CASE, known.isEmpty() ? "none" : "suggested");
    return new QuestionLinkSuggestions(true, known);
  }
}
