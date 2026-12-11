package com.usac.jobseeker.tracker.application.usecase.getmystagemessage;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.tracker.application.support.StageMessagePort;
import java.util.Objects;
import java.util.Optional;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Solo entre las propias: la
 * de otro candidato no devuelve nada. El mensaje es del reclutador y llega como texto plano.
 */
public class GetMyStageMessageService implements GetMyStageMessageUseCase {

  private static final String USE_CASE = "get_my_stage_message";

  private final StageMessagePort messages;
  private final UseCaseMetricsPort metrics;

  public GetMyStageMessageService(StageMessagePort messages, UseCaseMetricsPort metrics) {
    this.messages = Objects.requireNonNull(messages, "messages");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<String> execute(GetMyStageMessageQuery query) {
    Optional<String> found = messages.of(query.candidate(), query.applicationId());
    metrics.count(USE_CASE, found.isPresent() ? "found" : "none");
    return found;
  }
}
