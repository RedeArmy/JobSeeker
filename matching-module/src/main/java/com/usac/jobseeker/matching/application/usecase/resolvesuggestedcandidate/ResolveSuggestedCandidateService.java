package com.usac.jobseeker.matching.application.usecase.resolvesuggestedcandidate;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.SuggestionsDeniedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.model.RecruiterVerification;
import com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob.ContactRestrictions;
import com.usac.jobseeker.matching.application.usecase.suggestcandidatesforjob.RecruiterTrustPort;
import com.usac.jobseeker.matching.domain.model.CandidateProfileId;
import com.usac.jobseeker.matching.domain.model.JobPostingId;
import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). La confianza es la misma
 * que pide ver sugeridos (ADR-0029): sin `VERIFIED` no se contacta. «Mostrado» se lee del registro
 * de perfiles vistos, que se conserva lo que dice su retención (90 días por defecto).
 */
public class ResolveSuggestedCandidateService implements ResolveSuggestedCandidateUseCase {

  private static final String USE_CASE = "resolve_suggested_candidate";

  private final RecruiterTrustPort trust;
  private final SuggestionLookupPort lookup;
  private final ContactRestrictions restrictions;
  private final UseCaseMetricsPort metrics;
  private final Duration shownWithin;
  private final Clock clock;

  public ResolveSuggestedCandidateService(
      RecruiterTrustPort trust,
      SuggestionLookupPort lookup,
      ContactRestrictions restrictions,
      UseCaseMetricsPort metrics,
      Duration shownWithin,
      Clock clock) {
    this.trust = Objects.requireNonNull(trust, "trust");
    this.lookup = Objects.requireNonNull(lookup, "lookup");
    this.restrictions = Objects.requireNonNull(restrictions, "restrictions");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.shownWithin = Objects.requireNonNull(shownWithin, "shownWithin");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional(readOnly = true)
  public AccountId execute(ResolveSuggestedCandidateQuery query) {
    RecruiterVerification verification =
        trust
            .verificationOf(query.recruiter())
            .orElseThrow(
                () -> {
                  metrics.count(USE_CASE, "forbidden");
                  return new ForbiddenCapabilityException();
                });
    if (verification != RecruiterVerification.VERIFIED) {
      metrics.count(USE_CASE, "not_verified");
      throw new SuggestionsDeniedException(
          verification == RecruiterVerification.SUSPENDED
              ? SuggestionsDeniedException.Reason.SUSPENDED
              : SuggestionsDeniedException.Reason.NOT_VERIFIED);
    }
    CandidateProfileId profile = new CandidateProfileId(query.candidateProfileId());
    boolean shown =
        lookup.shownTo(
            query.recruiter(),
            new JobPostingId(query.jobPostingId()),
            profile,
            clock.instant().minus(shownWithin));
    // Mostrado a otro, para otra vacante, hace demasiado, ya no descubrible o inexistente: todo
    // responde igual, para no confirmar nada de un perfil que el reclutador no debe conocer.
    AccountId account =
        (shown ? lookup.contactableAccount(profile) : java.util.Optional.<AccountId>empty())
            // ADR-0035 §2: mostrado antes de una exclusión o de un proceso ya no alcanza.
            .filter(a -> !restrictions.forContact(query.recruiter()).contains(a))
            .orElseThrow(
                () -> {
                  metrics.count(USE_CASE, "not_found");
                  return new NotFoundException();
                });
    metrics.count(USE_CASE, "resolved");
    return account;
  }
}
