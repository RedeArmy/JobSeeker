package com.usac.jobseeker.auth.application.usecase.getproductmetrics;

import com.usac.jobseeker.auth.application.support.MeasurementPolicy;
import com.usac.jobseeker.auth.domain.service.SurveyStatistics;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.security.OperatorPolicyPort;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Para quien no es operador
 * no existe. Los operadores no cuentan en ninguna métrica: no son usuarios del producto.
 */
public class GetProductMetricsService implements GetProductMetricsUseCase {

  private static final String USE_CASE = "get_product_metrics";

  private final OperatorPolicyPort operators;
  private final MetricsReadPort read;
  private final MeasurementPolicy policy;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;

  public GetProductMetricsService(
      OperatorPolicyPort operators,
      MetricsReadPort read,
      MeasurementPolicy policy,
      UseCaseMetricsPort metrics,
      Clock clock) {
    this.operators = Objects.requireNonNull(operators, "operators");
    this.read = Objects.requireNonNull(read, "read");
    this.policy = Objects.requireNonNull(policy, "policy");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional(readOnly = true)
  public ProductMetrics execute(GetProductMetricsQuery query) {
    if (!operators.isOperator(query.operator())) {
      metrics.count(USE_CASE, "not_operator");
      throw new NotFoundException();
    }
    // El último día de la ventana tiene que haber terminado entero.
    LocalDate upTo =
        LocalDate.now(clock.withZone(ZoneOffset.UTC)).minusDays(policy.activeToDay() + 1L);
    List<MetricsReadPort.Cohort> cohort =
        read.cohort(upTo, policy.activeFromDay(), policy.activeToDay()).stream()
            .filter(c -> !operators.isOperator(c.account()))
            .toList();
    // Tampoco sus respuestas: probar el formulario no debe mover las métricas.
    List<MetricsReadPort.Answer> answers =
        read.answers().stream()
            .filter(a -> a.account() == null || !operators.isOperator(a.account()))
            .toList();
    metrics.count(USE_CASE, "ok");
    return new ProductMetrics(
        segment(cohort, answers, c -> true, a -> true),
        segment(
            cohort,
            answers,
            MetricsReadPort.Cohort::candidate,
            MetricsReadPort.Answer::asCandidate),
        segment(
            cohort,
            answers,
            MetricsReadPort.Cohort::recruiter,
            MetricsReadPort.Answer::asRecruiter));
  }

  private static ProductMetrics.Segment segment(
      List<MetricsReadPort.Cohort> cohort,
      List<MetricsReadPort.Answer> answers,
      Predicate<MetricsReadPort.Cohort> accounts,
      Predicate<MetricsReadPort.Answer> responses) {
    List<MetricsReadPort.Cohort> in = cohort.stream().filter(accounts).toList();
    List<MetricsReadPort.Answer> said = answers.stream().filter(responses).toList();
    return new ProductMetrics.Segment(
        SurveyStatistics.proportion(
            (int) in.stream().filter(MetricsReadPort.Cohort::active).count(), in.size()),
        SurveyStatistics.mean(said.stream().map(MetricsReadPort.Answer::susScore).toList()),
        SurveyStatistics.nps(said.stream().map(MetricsReadPort.Answer::npsScore).toList()));
  }
}
