package com.usac.jobseeker.job.application.usecase.validatejobeligibility;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.job.application.support.CandidateFactsPort;
import com.usac.jobseeker.job.application.support.EligibilityRulesStorePort;
import com.usac.jobseeker.job.application.support.InvitationLookupPort;
import com.usac.jobseeker.job.domain.model.CandidateFacts;
import com.usac.jobseeker.job.domain.model.EligibilityRule;
import com.usac.jobseeker.job.domain.model.EligibilityVerdict;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.service.EligibilityEvaluator;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Sin reglas activas no
 * pregunta nada a `cv`: la mayoría de las vacantes no tiene reglas y postular no debe pagar esa
 * lectura. La invitación se consulta antes que el perfil, porque la salta por completo
 * (BR-ELIG-10).
 */
public class ValidateJobEligibilityService implements ValidateJobEligibilityUseCase {

  private static final String USE_CASE = "validate_job_eligibility";

  private final EligibilityRulesStorePort rules;
  private final CandidateFactsPort facts;
  private final InvitationLookupPort invitations;
  private final UseCaseMetricsPort metrics;

  public ValidateJobEligibilityService(
      EligibilityRulesStorePort rules,
      CandidateFactsPort facts,
      InvitationLookupPort invitations,
      UseCaseMetricsPort metrics) {
    this.rules = Objects.requireNonNull(rules, "rules");
    this.facts = Objects.requireNonNull(facts, "facts");
    this.invitations = Objects.requireNonNull(invitations, "invitations");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional(readOnly = true)
  public JobEligibilityResult execute(ValidateJobEligibilityQuery query) {
    JobPostingId posting = new JobPostingId(query.jobPostingId());
    // Todas, no solo las activas: la posición de una incumplida es la que tiene en la vacante.
    List<EligibilityRule> all = rules.findByPosting(posting);
    EligibilityVerdict verdict;
    if (all.stream().noneMatch(EligibilityRule::active)) {
      verdict = new EligibilityVerdict(List.of(), false);
    } else if (invitations.isInvited(posting, query.candidate())) {
      verdict = EligibilityEvaluator.evaluate(all, CandidateFacts.NONE, true);
    } else {
      verdict = EligibilityEvaluator.evaluate(all, facts.of(query.candidate()), false);
    }
    metrics.count(USE_CASE, outcome(verdict));
    return JobEligibilityResult.of(verdict);
  }

  private static String outcome(EligibilityVerdict verdict) {
    if (verdict.invited()) {
      return "invited";
    }
    return verdict.eligible() ? "eligible" : "not_eligible";
  }
}
