package com.usac.jobseeker.job.application.usecase.checkcandidateseligibility;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.support.CandidateFactsPort;
import com.usac.jobseeker.job.application.support.CandidateInvitationStorePort;
import com.usac.jobseeker.job.application.support.EligibilityRulesStorePort;
import com.usac.jobseeker.job.application.support.JobChange;
import com.usac.jobseeker.job.application.usecase.validatejobeligibility.JobEligibilityResult;
import com.usac.jobseeker.job.domain.model.CandidateFacts;
import com.usac.jobseeker.job.domain.model.EligibilityRule;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobPostingId;
import com.usac.jobseeker.job.domain.service.EligibilityEvaluator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Lee las reglas y las
 * invitaciones una sola vez para todos; el perfil solo de quien no está invitado y solo si hay
 * alguna regla activa. Es la misma evaluación que al postular (`validatejobeligibility`).
 */
public class CheckCandidatesEligibilityService implements CheckCandidatesEligibilityUseCase {

  private static final String USE_CASE = "check_candidates_eligibility";

  private final EligibilityRulesStorePort rules;
  private final CandidateFactsPort facts;
  private final CandidateInvitationStorePort invitations;
  private final JobChange change;

  public CheckCandidatesEligibilityService(
      EligibilityRulesStorePort rules,
      CandidateFactsPort facts,
      CandidateInvitationStorePort invitations,
      JobChange change) {
    this.rules = Objects.requireNonNull(rules, "rules");
    this.facts = Objects.requireNonNull(facts, "facts");
    this.invitations = Objects.requireNonNull(invitations, "invitations");
    this.change = Objects.requireNonNull(change, "change");
  }

  @Override
  @Transactional(readOnly = true)
  public Map<AccountId, JobEligibilityResult> execute(CheckCandidatesEligibilityQuery query) {
    JobPosting posting =
        change.requireOwned(USE_CASE, query.owner(), new JobPostingId(query.jobPostingId()));
    List<EligibilityRule> all = rules.findByPosting(posting.id());
    boolean anyActive = all.stream().anyMatch(EligibilityRule::active);
    Set<AccountId> invited =
        query.candidates().isEmpty()
            ? Set.of()
            : invitations.invitedAmong(posting.id(), query.candidates());
    Map<AccountId, JobEligibilityResult> results = new LinkedHashMap<>();
    for (AccountId candidate : query.candidates()) {
      boolean isInvited = invited.contains(candidate);
      CandidateFacts known = !anyActive || isInvited ? CandidateFacts.NONE : facts.of(candidate);
      results.put(
          candidate,
          !anyActive
              ? new JobEligibilityResult(isInvited, List.of())
              : JobEligibilityResult.of(EligibilityEvaluator.evaluate(all, known, isInvited)));
    }
    change.done(USE_CASE, "checked");
    return results;
  }
}
