package com.usac.jobseeker.job.infrastructure.adapter.in.scheduled;

import com.usac.jobseeker.job.application.usecase.executescheduledjobpostingtransitions.ExecuteScheduledJobPostingTransitionsUseCase;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Dispara las transiciones programadas que ya vencieron (BR-JOB-12). El `@Scheduled` vive aquí y no
 * en el caso de uso (ARCH-09). Cada minuto: una publicación que se programa para una hora no debe
 * tardar más que eso en salir, y el planificador arrienda el trabajo para que dos instancias no lo
 * repitan.
 */
public class ExecuteScheduledJobPostingTransitionsJob {

  private static final Logger LOG =
      LoggerFactory.getLogger(ExecuteScheduledJobPostingTransitionsJob.class);

  private final ExecuteScheduledJobPostingTransitionsUseCase execute;

  public ExecuteScheduledJobPostingTransitionsJob(
      ExecuteScheduledJobPostingTransitionsUseCase execute) {
    this.execute = Objects.requireNonNull(execute, "execute");
  }

  // Un fallo (la base no responde) no debe tumbar el planificador: se registra y el minuto
  // siguiente se repite.
  @SuppressWarnings("PMD.AvoidCatchingGenericException")
  @Scheduled(
      initialDelayString = "${jobseeker.job.scheduling.initial-delay:1m}",
      fixedDelayString = "${jobseeker.job.scheduling.interval:1m}")
  public void run() {
    try {
      execute.execute();
    } catch (RuntimeException failure) {
      LOG.error(
          "event=scheduled_transitions_failed Falló la ejecución de transiciones programadas",
          failure);
    }
  }
}
