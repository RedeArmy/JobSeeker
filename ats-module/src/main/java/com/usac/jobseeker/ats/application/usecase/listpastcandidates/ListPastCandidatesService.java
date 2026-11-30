package com.usac.jobseeker.ats.application.usecase.listpastcandidates;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.PastCandidates;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/** Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). */
public class ListPastCandidatesService implements ListPastCandidatesUseCase {

  private static final String USE_CASE = "list_past_candidates";

  private final ActorCapabilityPort capabilities;
  private final PastCandidates past;
  private final UseCaseMetricsPort metrics;

  public ListPastCandidatesService(
      ActorCapabilityPort capabilities, PastCandidates past, UseCaseMetricsPort metrics) {
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.past = Objects.requireNonNull(past, "past");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional(readOnly = true)
  public List<PastCandidate> execute(AccountId recruiter) {
    if (!capabilities.isRecruiter(recruiter)) {
      metrics.count(USE_CASE, "forbidden");
      throw new ForbiddenCapabilityException();
    }
    List<PastCandidate> result =
        past.of(recruiter).entrySet().stream()
            .map(
                e ->
                    new PastCandidate(
                        e.getKey().value(), e.getValue().fullName(), e.getValue().headline()))
            .sorted(
                Comparator.comparing(PastCandidate::fullName)
                    .thenComparing(PastCandidate::accountId))
            .toList();
    metrics.count(USE_CASE, "listed");
    return result;
  }
}
