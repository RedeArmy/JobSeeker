package com.usac.jobseeker.auth.application.usecase.listrecruiters;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.security.OperatorPolicyPort;
import com.usac.jobseeker.common.domain.error.FieldViolation;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Para quien no es operador
 * la lista no existe (BR-ACCT-11).
 */
public class ListRecruitersService implements ListRecruitersUseCase {

  private static final String USE_CASE = "list_recruiters";

  private final OperatorPolicyPort operators;
  private final RecruiterDirectoryPort directory;
  private final UseCaseMetricsPort metrics;

  public ListRecruitersService(
      OperatorPolicyPort operators, RecruiterDirectoryPort directory, UseCaseMetricsPort metrics) {
    this.operators = Objects.requireNonNull(operators, "operators");
    this.directory = Objects.requireNonNull(directory, "directory");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional(readOnly = true)
  public RecruiterPage execute(ListRecruitersQuery query) {
    if (!operators.isOperator(query.operator())) {
      metrics.count(USE_CASE, "not_operator");
      throw new NotFoundException();
    }
    if (query.page() < 0 || query.page() > ListRecruitersQuery.MAX_PAGE) {
      throw new ValidationFailedException(List.of(new FieldViolation("page", "OUT_OF_RANGE")));
    }
    if (query.size() < 1 || query.size() > ListRecruitersQuery.MAX_SIZE) {
      throw new ValidationFailedException(List.of(new FieldViolation("size", "OUT_OF_RANGE")));
    }
    // Se pide una de más para saber si hay otra página sin contar toda la tabla.
    List<RecruiterSummary> found =
        directory.findByVerification(
            query.verification(), (long) query.page() * query.size(), query.size() + 1);
    boolean hasNext = found.size() > query.size();
    metrics.count(USE_CASE, "ok");
    return new RecruiterPage(hasNext ? found.subList(0, query.size()) : found, hasNext);
  }
}
