package com.usac.jobseeker.job.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.suggestquestionlink.QuestionFieldSuggestionPort;
import com.usac.jobseeker.job.application.usecase.suggestquestionlink.QuestionLinkSuggestions;
import com.usac.jobseeker.job.application.usecase.suggestquestionlink.SuggestQuestionLinkCommand;
import com.usac.jobseeker.job.application.usecase.suggestquestionlink.SuggestQuestionLinkService;
import com.usac.jobseeker.job.domain.model.ProfileField;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** La sugerencia del vínculo de una pregunta (BR-APPQ-04, TDD de job §10.9, sub-paso 5). */
class SuggestQuestionLinkTest {

  private final JobFixture f = new JobFixture();
  private final Set<AccountId> pilot = new HashSet<>();
  private final List<String> asked = new ArrayList<>();
  private Optional<List<QuestionFieldSuggestionPort.Suggestion>> answer =
      Optional.of(
          List.of(
              new QuestionFieldSuggestionPort.Suggestion("YEARS_OF_EXPERIENCE", 0.8),
              new QuestionFieldSuggestionPort.Suggestion("FAVOURITE_COLOUR", 0.7)));
  private final SuggestQuestionLinkService suggest =
      new SuggestQuestionLinkService(
          prompt -> {
            asked.add(prompt);
            return answer;
          },
          f.change,
          new FeatureFlagsPort() {
            @Override
            public boolean isEnabled(String flag) {
              return false;
            }

            @Override
            public boolean isEnabledFor(String flag, AccountId account) {
              return FeatureFlags.APPLICATION_QUESTIONS.equals(flag) && pilot.contains(account);
            }
          },
          (u, o) -> f.metrics.add(u + ":" + o));

  private QuestionLinkSuggestions ask(String prompt) {
    return suggest.execute(new SuggestQuestionLinkCommand(f.owner, prompt));
  }

  @Test
  void theModelsFieldsComeBackInOrderAndAnUnknownOneIsIgnored() {
    pilot.add(f.owner);

    QuestionLinkSuggestions found = ask("  ¿Cuántos años llevas programando?  ");

    assertThat(asked).containsExactly("¿Cuántos años llevas programando?");
    assertThat(found.available()).isTrue();
    assertThat(found.suggestions())
        .extracting(QuestionLinkSuggestions.Suggested::field)
        .containsExactly(ProfileField.YEARS_OF_EXPERIENCE);
    assertThat(f.metrics).contains("suggest_question_link:suggested");
  }

  // Sin el modelo no hay sugerencia, pero nunca un error: se vincula a mano.
  @Test
  void withoutTheModelItSaysSo() {
    pilot.add(f.owner);
    answer = Optional.empty();

    QuestionLinkSuggestions found = ask("¿Por qué?");

    assertThat(found.available()).isFalse();
    assertThat(found.suggestions()).isEmpty();
    assertThat(f.metrics).contains("suggest_question_link:unavailable");
  }

  @Test
  void itNeedsTheFlagAndAText() {
    assertThatThrownBy(() -> ask("¿Por qué?")).isInstanceOf(NotFoundException.class);
    pilot.add(f.owner);
    assertThatThrownBy(() -> ask("   ")).isInstanceOf(ValidationFailedException.class);
    String tooLong = "x".repeat(501);
    assertThatThrownBy(() -> ask(tooLong)).isInstanceOf(ValidationFailedException.class);
    assertThat(asked).isEmpty();
  }
}
