package com.usac.jobseeker.job.application.usecase.assignorphanedposting;

import com.usac.jobseeker.common.application.audit.AuditEntry;
import com.usac.jobseeker.common.application.audit.AuditPort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.security.OperatorPolicyPort;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.job.application.support.OrphanedPostings;
import com.usac.jobseeker.job.application.support.PostingTransferPort;
import com.usac.jobseeker.job.application.support.SuccessionPort;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Solo sobre una vacante que
 * de verdad esté sin gestor (`404` si no), y solo a un miembro activo de **su** empresa que pueda
 * recibir (`NOT_ELIGIBLE`): un operador no puede mover procesos entre empresas ni quitárselos a
 * quien los atiende. Queda en la auditoría y se avisa a quien la recibe.
 */
public class AssignOrphanedPostingService implements AssignOrphanedPostingUseCase {

  private static final String USE_CASE = "assign_orphaned_posting";

  private final OperatorPolicyPort operators;
  private final OrphanedPostings orphans;
  private final Effects effects;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;

  public AssignOrphanedPostingService(
      OperatorPolicyPort operators,
      OrphanedPostings orphans,
      Effects effects,
      UseCaseMetricsPort metrics,
      Clock clock) {
    this.operators = Objects.requireNonNull(operators, "operators");
    this.orphans = Objects.requireNonNull(orphans, "orphans");
    this.effects = Objects.requireNonNull(effects, "effects");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public void execute(AssignOrphanedPostingCommand command) {
    if (!operators.isOperator(command.operator())) {
      metrics.count(USE_CASE, "not_operator");
      throw new NotFoundException();
    }
    var process =
        orphans.find().stream()
            .filter(o -> o.posting().id().value().equals(command.jobPostingId()))
            .findFirst()
            .orElseThrow(
                () -> {
                  metrics.count(USE_CASE, "not_orphaned");
                  return new NotFoundException();
                });
    if (!effects.succession().canReceive(command.assignee(), process.companyId())) {
      metrics.count(USE_CASE, "not_eligible");
      throw new ValidationFailedException(List.of(new FieldViolation("accountId", "NOT_ELIGIBLE")));
    }
    if (!effects
        .postings()
        .assign(
            process.posting().id(),
            process.posting().recruiterAccountId(),
            command.assignee(),
            clock.instant())) {
      throw new StaleStateException();
    }
    effects.succession().notify(command.assignee(), "POSTINGS_RECEIVED");
    effects
        .audit()
        .append(
            new AuditEntry(
                command.operator(),
                "ORPHANED_POSTING_ASSIGNED",
                "JOB_POSTING",
                command.jobPostingId(),
                Map.of("to", command.assignee().toString())));
    metrics.count(USE_CASE, "assigned");
  }

  /** Lo que escribe la asignación; agrupado para no pasar de siete parámetros. */
  public record Effects(PostingTransferPort postings, SuccessionPort succession, AuditPort audit) {}
}
