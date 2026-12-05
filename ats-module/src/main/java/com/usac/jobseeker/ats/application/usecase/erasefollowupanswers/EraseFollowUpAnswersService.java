package com.usac.jobseeker.ats.application.usecase.erasefollowupanswers;

import com.usac.jobseeker.ats.application.support.FollowUpStorePort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). Las respuestas son texto
 * libre de la persona; las preguntas, el estado y las fechas se conservan, como el resto del
 * historial de la postulación (BR-DATA-05). Repetirlo no hace nada nuevo: es idempotente.
 */
public class EraseFollowUpAnswersService implements EraseFollowUpAnswersUseCase {

  private static final String USE_CASE = "erase_follow_up_answers";

  private final FollowUpStorePort store;
  private final UseCaseMetricsPort metrics;

  public EraseFollowUpAnswersService(FollowUpStorePort store, UseCaseMetricsPort metrics) {
    this.store = Objects.requireNonNull(store, "store");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  @Transactional
  public void execute(EraseFollowUpAnswersCommand command) {
    store.eraseAnswersOf(command.candidate());
    metrics.count(USE_CASE, "erased");
  }
}
