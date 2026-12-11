package com.usac.jobseeker.ats.application.usecase.managestagemessages;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.OwnedJobPort;
import com.usac.jobseeker.ats.application.support.StageMessageStorePort;
import com.usac.jobseeker.ats.domain.model.PipelineStage;
import com.usac.jobseeker.ats.domain.model.StageMessage;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). REQ-R-06: el reclutador
 * deja un texto breve para el candidato en cada columna de su vacante. Una vacante ajena no existe
 * para quien llama (`404`, BR-VIS-03). El mensaje solo se muestra dentro de la aplicación: ADR-0022
 * impide que el correo lleve texto libre.
 */
public class ManageStageMessagesService implements ManageStageMessagesUseCase {

  private static final String USE_CASE = "manage_stage_messages";

  private final ActorCapabilityPort capabilities;
  private final OwnedJobPort jobs;
  private final StageMessageStorePort messages;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;

  public ManageStageMessagesService(
      ActorCapabilityPort capabilities,
      OwnedJobPort jobs,
      StageMessageStorePort messages,
      UseCaseMetricsPort metrics,
      Clock clock) {
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.jobs = Objects.requireNonNull(jobs, "jobs");
    this.messages = Objects.requireNonNull(messages, "messages");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  @Transactional
  public Map<PipelineStage, String> execute(ManageStageMessagesCommand command) {
    if (!capabilities.isRecruiter(command.recruiter())) {
      metrics.count(USE_CASE, "forbidden");
      throw new ForbiddenCapabilityException();
    }
    if (jobs.jobStatus(command.recruiter(), command.jobPostingId()).isEmpty()) {
      metrics.count(USE_CASE, "not_found");
      throw new NotFoundException();
    }
    switch (command) {
      case ManageStageMessagesCommand.Set set ->
          messages.upsert(
              set.jobPostingId(), set.stage(), StageMessage.clean(set.body()), clock.instant());
      case ManageStageMessagesCommand.Clear clear ->
          messages.delete(clear.jobPostingId(), clear.stage());
    }
    metrics.count(USE_CASE, command.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT));
    return messages.findByJob(command.jobPostingId());
  }
}
