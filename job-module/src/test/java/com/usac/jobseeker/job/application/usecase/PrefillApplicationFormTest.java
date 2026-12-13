package com.usac.jobseeker.job.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.JobPostingView;
import com.usac.jobseeker.job.application.support.PostingVisibility;
import com.usac.jobseeker.job.application.usecase.prefillapplicationform.ApplicationForm;
import com.usac.jobseeker.job.application.usecase.prefillapplicationform.PrefillApplicationFormQuery;
import com.usac.jobseeker.job.application.usecase.prefillapplicationform.PrefillApplicationFormService;
import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import com.usac.jobseeker.job.domain.model.CandidateFacts;
import com.usac.jobseeker.job.domain.model.EligibilityRule;
import com.usac.jobseeker.job.domain.model.EligibilityRuleType;
import com.usac.jobseeker.job.domain.model.MappingSource;
import com.usac.jobseeker.job.domain.model.ProfileField;
import com.usac.jobseeker.job.domain.model.QuestionType;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** El formulario de postulación de un candidato (TDD de job §10.9, sub-paso 4). */
class PrefillApplicationFormTest {

  private final JobFixture f = new JobFixture();
  private final ApplicationQuestionsUseCasesTest.Questions questions =
      new ApplicationQuestionsUseCasesTest.Questions();
  private final Set<AccountId> pilot = new HashSet<>();
  private final AccountId candidate = new AccountId(UUID.randomUUID());
  private final PrefillApplicationFormService prefill =
      new PrefillApplicationFormService(
          f.store,
          questions,
          new PrefillApplicationFormService.Eligibility(
              f.store.eligibility,
              f.store.eligibility,
              f.store.eligibility,
              new PostingVisibility(f.store, f.store.hiding)),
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

  private static final ApplicationQuestion MODALITY =
      new ApplicationQuestion(
          QuestionType.MULTIPLE_CHOICE,
          "¿Qué modalidad prefieres?",
          true,
          List.of(),
          ProfileField.DESIRED_MODALITY,
          null,
          MappingSource.MANUAL);
  private static final ApplicationQuestion WHY =
      new ApplicationQuestion(
          QuestionType.SINGLE_CHOICE,
          "¿Cómo supiste de la vacante?",
          false,
          List.of("Un amigo", "Internet"),
          null,
          null,
          null);

  private JobPostingView published() {
    JobPostingView posting = JobStates.published(f);
    questions.replace(posting.posting().id(), List.of(MODALITY, WHY));
    f.store.eligibility.facts.put(
        candidate,
        new CandidateFacts(
            "GT",
            Set.of(),
            null,
            null,
            com.usac.jobseeker.job.domain.model.WorkModality.REMOTE,
            null,
            Map.of(),
            true,
            null,
            null,
            null));
    return posting;
  }

  private ApplicationForm form(JobPostingView posting) {
    return prefill.execute(
        new PrefillApplicationFormQuery(candidate, posting.posting().id().value()));
  }

  @Test
  void theFormCarriesTheCatalogAndWhatTheProfileAlreadyAnswers() {
    pilot.add(f.owner);
    ApplicationForm form = form(published());

    assertThat(form.questions()).hasSize(2);
    ApplicationForm.AskedQuestion modality = form.questions().get(0);
    assertThat(modality.options()).containsExactly("REMOTE", "HYBRID", "ONSITE");
    assertThat(modality.prefilled()).containsExactly("REMOTE");
    assertThat(modality.field()).isEqualTo("DESIRED_MODALITY");
    ApplicationForm.AskedQuestion why = form.questions().get(1);
    assertThat(why.position()).isEqualTo(1);
    assertThat(why.options()).containsExactly("Un amigo", "Internet");
    assertThat(why.prefilled()).isEmpty();
    assertThat(f.metrics).contains("prefill_application_form:prefilled");
  }

  // ADR-0033: sin la bandera en el dueño se postula con un clic, aunque haya preguntas guardadas.
  @Test
  void withoutTheFlagOnTheOwnerTheFormIsEmpty() {
    ApplicationForm form = form(published());

    assertThat(form.questions()).isEmpty();
    pilot.add(f.owner);
    assertThat(form(published()).fingerprint()).isNotEqualTo(form.fingerprint());
  }

  // BR-JOB-11 y BR-ELIG-04: lo que el candidato no ve tampoco tiene formulario.
  @Test
  void aPostingTheCandidateCannotSeeHasNoForm() {
    pilot.add(f.owner);
    JobPostingView draft = f.draft();
    assertThatThrownBy(() -> form(draft)).isInstanceOf(NotFoundException.class);

    JobPostingView posting = published();
    f.store.eligibility.rules.put(
        posting.posting().id(),
        List.of(
            new EligibilityRule(
                EligibilityRuleType.COUNTRY_OF_RESIDENCE,
                true,
                true,
                List.of("SV"),
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null)));
    assertThatThrownBy(() -> form(posting)).isInstanceOf(NotFoundException.class);
  }
}
