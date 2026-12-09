package com.usac.jobseeker.ats.application.usecase.eraseanswerfiles;

import com.usac.jobseeker.ats.application.support.AnswerFileStorePort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.outbox.DomainEventPublisherPort;
import com.usac.jobseeker.common.application.outbox.OutboxEvent;
import com.usac.jobseeker.common.application.storage.FileDeletionRequested;
import com.usac.jobseeker.common.application.storage.StoredObjectKey;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.MDC;
import org.springframework.transaction.annotation.Transactional;

public class EraseAnswerFilesService implements EraseAnswerFilesUseCase {

  private static final String USE_CASE = "erase_answer_files";
  private static final String AGGREGATE_TYPE = "ANSWER_FILES";
  private static final String TRACE_ID_KEY = "traceId";

  private final AnswerFileStorePort files;
  private final DomainEventPublisherPort events;
  private final UseCaseMetricsPort metrics;
  private final Supplier<UUID> ids;

  public EraseAnswerFilesService(
      AnswerFileStorePort files,
      DomainEventPublisherPort events,
      UseCaseMetricsPort metrics,
      Supplier<UUID> ids) {
    this.files = Objects.requireNonNull(files, "files");
    this.events = Objects.requireNonNull(events, "events");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  // Las filas se marcan y el borrado físico se pide en la misma transacción: si esta se deshace no
  // se borra nada, y si el almacén falla, el consumidor de la bandeja reintenta (ADR-0021 §6). La
  // postulación conserva la fila y ve «archivo eliminado por el titular».
  @Override
  @Transactional
  public void execute(AccountId candidate) {
    List<StoredObjectKey> keys =
        files.eraseOf(candidate).stream().map(StoredObjectKey::new).toList();
    if (keys.isEmpty()) {
      metrics.count(USE_CASE, "nothing");
      return;
    }
    events.publish(
        new OutboxEvent(
            ids.get(),
            AGGREGATE_TYPE,
            candidate.value(),
            OutboxEvent.FIRST_EVENT_VERSION,
            FileDeletionRequested.EVENT_TYPE,
            OutboxEvent.FIRST_EVENT_VERSION,
            FileDeletionRequested.payload(keys),
            MDC.get(TRACE_ID_KEY)));
    metrics.count(USE_CASE, "erased");
  }
}
