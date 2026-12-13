package com.usac.jobseeker.job.application.usecase.prefillapplicationform;

import com.usac.jobseeker.common.application.features.FeatureFlags;
import com.usac.jobseeker.common.application.features.FeatureFlagsPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.job.application.support.ApplicationQuestionsStorePort;
import com.usac.jobseeker.job.application.support.CandidateFactsPort;
import com.usac.jobseeker.job.application.support.EligibilityRulesStorePort;
import com.usac.jobseeker.job.application.support.InvitationLookupPort;
import com.usac.jobseeker.job.application.support.JobPostingStorePort;
import com.usac.jobseeker.job.application.support.PostingVisibility;
import com.usac.jobseeker.job.domain.model.ApplicationQuestion;
import com.usac.jobseeker.job.domain.model.CandidateFacts;
import com.usac.jobseeker.job.domain.model.EligibilityRule;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.service.AnswerPrefiller;
import com.usac.jobseeker.job.domain.service.EligibilityEvaluator;
import com.usac.jobseeker.job.domain.service.FormFingerprint;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

public class PrefillApplicationFormService implements PrefillApplicationFormUseCase {

  private static final String USE_CASE = "prefill_application_form";

  private final JobPostingStorePort postings;
  private final ApplicationQuestionsStorePort questions;
  private final Eligibility eligibility;
  private final FeatureFlagsPort flags;
  private final UseCaseMetricsPort metrics;

  /** Lo que hace falta para saber si la vacante existe para este candidato (BR-ELIG-04). */
  public record Eligibility(
      EligibilityRulesStorePort rules,
      InvitationLookupPort invitations,
      CandidateFactsPort facts,
      PostingVisibility visibility) {

    public Eligibility {
      Objects.requireNonNull(rules, "rules");
      Objects.requireNonNull(invitations, "invitations");
      Objects.requireNonNull(facts, "facts");
      Objects.requireNonNull(visibility, "visibility");
    }
  }

  public PrefillApplicationFormService(
      JobPostingStorePort postings,
      ApplicationQuestionsStorePort questions,
      Eligibility eligibility,
      FeatureFlagsPort flags,
      UseCaseMetricsPort metrics) {
    this.postings = Objects.requireNonNull(postings, "postings");
    this.questions = Objects.requireNonNull(questions, "questions");
    this.eligibility = Objects.requireNonNull(eligibility, "eligibility");
    this.flags = Objects.requireNonNull(flags, "flags");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional(readOnly = true)
  public ApplicationForm execute(PrefillApplicationFormQuery query) {
    JobPostingId id = new JobPostingId(query.jobPostingId());
    JobPosting posting =
        postings
            .findById(id)
            .filter(p -> p.status().isVisibleToCandidates())
            .orElseThrow(this::notFound);
    if (eligibility.visibility().isHidden(id, query.candidate())) {
      throw notFound();
    }
    CandidateFacts facts = eligibility.facts().of(query.candidate());
    // BR-ELIG-04: una vacante que una regla le oculta no existe para él, tampoco su formulario.
    List<EligibilityRule> rules = eligibility.rules().findByPosting(id);
    if (rules.stream().anyMatch(EligibilityRule::active)
        && !eligibility.invitations().isInvited(id, query.candidate())
        && EligibilityEvaluator.evaluate(rules, facts, false).hidden()) {
      throw notFound();
    }
    // La bandera se mira en el dueño: es quien configuró las preguntas (ADR-0033).
    List<ApplicationQuestion> asked =
        flags.isEnabledFor(FeatureFlags.APPLICATION_QUESTIONS, posting.recruiterAccountId())
            ? questions.findByPosting(id)
            : List.of();
    List<ApplicationForm.AskedQuestion> form = new ArrayList<>();
    for (int i = 0; i < asked.size(); i++) {
      form.add(asked(i, asked.get(i), facts, posting));
    }
    metrics.count(USE_CASE, form.isEmpty() ? "empty" : "prefilled");
    return new ApplicationForm(FormFingerprint.of(asked), form);
  }

  private static ApplicationForm.AskedQuestion asked(
      int position, ApplicationQuestion q, CandidateFacts facts, JobPosting posting) {
    return new ApplicationForm.AskedQuestion(
        position,
        q.type().name(),
        q.prompt(),
        q.required(),
        q.linked() ? q.field().catalog() : q.options(),
        q.linked() ? q.field().name() : null,
        q.fieldParameter(),
        AnswerPrefiller.prefill(q, facts, posting.details().salary()));
  }

  private NotFoundException notFound() {
    metrics.count(USE_CASE, "not_found");
    return new NotFoundException();
  }
}
