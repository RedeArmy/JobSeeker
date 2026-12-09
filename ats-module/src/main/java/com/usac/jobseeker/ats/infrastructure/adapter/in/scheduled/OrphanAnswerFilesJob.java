package com.usac.jobseeker.ats.infrastructure.adapter.in.scheduled;

import com.usac.jobseeker.ats.application.usecase.reconcileorphananswerfiles.ReconcileOrphanAnswerFilesUseCase;
import com.usac.jobseeker.common.domain.error.UpstreamUnavailableException;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Dispara la reconciliación de archivos de respuesta huérfanos (ADR-0021 §2). El `@Scheduled` vive
 * aquí y no en el caso de uso (ARCH-09). La espera inicial evita competir con un arranque recién
 * hecho o con las pruebas, y un almacén caído solo pospone la pasada.
 */
public class OrphanAnswerFilesJob {

  private static final Logger LOG = LoggerFactory.getLogger(OrphanAnswerFilesJob.class);

  private final ReconcileOrphanAnswerFilesUseCase reconcile;

  public OrphanAnswerFilesJob(ReconcileOrphanAnswerFilesUseCase reconcile) {
    this.reconcile = Objects.requireNonNull(reconcile, "reconcile");
  }

  @Scheduled(
      initialDelayString = "${jobseeker.ats.files.orphan-reconciliation-initial-delay:20m}",
      fixedDelayString = "${jobseeker.ats.files.orphan-reconciliation-interval:6h}")
  public void run() {
    try {
      reconcile.execute();
    } catch (UpstreamUnavailableException _) {
      LOG.warn(
          "event=orphan_answer_reconciliation_skipped Almacén no disponible; se reintenta en la"
              + " próxima pasada");
    }
  }
}
