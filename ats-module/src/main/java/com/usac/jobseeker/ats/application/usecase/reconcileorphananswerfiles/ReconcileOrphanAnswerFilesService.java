package com.usac.jobseeker.ats.application.usecase.reconcileorphananswerfiles;

import com.usac.jobseeker.ats.application.support.AnswerFileStorePort;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.storage.FilePurpose;
import com.usac.jobseeker.common.application.storage.ObjectPage;
import com.usac.jobseeker.common.application.storage.ObjectStoragePort;
import com.usac.jobseeker.common.application.storage.StoredObjectKey;
import com.usac.jobseeker.common.domain.error.UpstreamUnavailableException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionOperations;

public class ReconcileOrphanAnswerFilesService implements ReconcileOrphanAnswerFilesUseCase {

  private static final Logger LOG =
      LoggerFactory.getLogger(ReconcileOrphanAnswerFilesService.class);
  private static final String USE_CASE = "reconcile_orphan_answer_files";

  private final ObjectStoragePort storage;
  private final AnswerFileStorePort files;
  private final TransactionOperations transactions;
  private final AnswerFileReconciliationPolicy policy;
  private final UseCaseMetricsPort metrics;
  private final Clock clock;

  // Dónde siguió la última pasada; vuelve al principio al acabar. Por instancia: dos instancias que
  // recorran partes distintas solo adelantan el trabajo.
  private final AtomicReference<String> resumeAfter = new AtomicReference<>("");

  public ReconcileOrphanAnswerFilesService(
      ObjectStoragePort storage,
      AnswerFileStorePort files,
      TransactionOperations transactions,
      AnswerFileReconciliationPolicy policy,
      UseCaseMetricsPort metrics,
      Clock clock) {
    this.storage = Objects.requireNonNull(storage, "storage");
    this.files = Objects.requireNonNull(files, "files");
    this.transactions = Objects.requireNonNull(transactions, "transactions");
    this.policy = Objects.requireNonNull(policy, "policy");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  // Dos huérfanos distintos: la fila subida que nadie usó (se quita fila y objeto) y el objeto que
  // quedó sin fila porque falló el alta (se borra solo el objeto). Nunca se toca una clave de otra
  // forma ni un objeto joven, para no borrar un archivo que está subiéndose.
  @Override
  public synchronized Result execute() {
    Instant oldEnough = clock.instant().minus(policy.grace());
    int expired = removeExpired(oldEnough);
    List<StoredObjectKey> orphans = new ArrayList<>();
    int scanned;
    try {
      scanned = scan(oldEnough, orphans);
    } catch (UpstreamUnavailableException e) {
      metrics.count(USE_CASE, "unavailable");
      throw e;
    }
    if (orphans.size() > policy.deleteLimit()) {
      metrics.count(USE_CASE, "halted");
      LOG.error(
          "event=orphan_answer_reconciliation_halted orphans={} limit={} Demasiados archivos sin"
              + " referencia en una pasada: no se borró ninguno del almacén, revisar antes de"
              + " seguir",
          orphans.size(),
          policy.deleteLimit());
      return new Result(expired, scanned, orphans.size(), expired, true);
    }
    orphans.forEach(storage::delete);
    metrics.count(USE_CASE, orphans.isEmpty() && expired == 0 ? "clean" : "deleted");
    LOG.info(
        "event=orphan_answer_reconciliation expired={} scanned={} orphans={} Reconciliación de"
            + " archivos de respuesta",
        expired,
        scanned,
        orphans.size());
    return new Result(expired, scanned, orphans.size(), expired + orphans.size(), false);
  }

  // Quita las filas y después los objetos: si el borrado del objeto falla, queda sin fila y el
  // recorrido del almacén lo encuentra en la pasada siguiente.
  private int removeExpired(Instant oldEnough) {
    List<String> keys =
        transactions.execute(
            status -> files.discardUnattachedBefore(oldEnough, policy.expiredBatch()));
    List<String> removed = keys == null ? List.of() : keys;
    for (String key : removed) {
      try {
        storage.delete(new StoredObjectKey(key));
      } catch (UpstreamUnavailableException _) {
        LOG.warn("event=orphan_answer_delete_deferred Borrado diferido a la próxima pasada");
      }
    }
    return removed.size();
  }

  private int scan(Instant oldEnough, List<StoredObjectKey> orphans) {
    int scanned = 0;
    String cursor = resumeAfter.get();
    boolean more = true;
    while (more && scanned < policy.scanLimit()) {
      ObjectPage page = storage.list(FilePurpose.ANSWER, cursor, policy.pageSize());
      scanned += page.objects().size();
      orphans.addAll(orphansIn(page, oldEnough));
      cursor = page.lastKey();
      more = page.truncated() && !page.objects().isEmpty();
    }
    resumeAfter.set(more ? cursor : "");
    return scanned;
  }

  private List<StoredObjectKey> orphansIn(ObjectPage page, Instant oldEnough) {
    List<StoredObjectKey> candidates = new ArrayList<>();
    for (ObjectPage.Entry entry : page.objects()) {
      if (entry.lastModified().isAfter(oldEnough)) {
        continue;
      }
      try {
        StoredObjectKey key = new StoredObjectKey(entry.key());
        if (key.value().startsWith(FilePurpose.ANSWER.prefix() + "/")) {
          candidates.add(key);
        }
      } catch (IllegalArgumentException _) {
        LOG.warn("event=orphan_answer_unknown_key Objeto con una clave que la aplicación no crea");
      }
    }
    if (candidates.isEmpty()) {
      return candidates;
    }
    Set<String> referenced =
        files.referenced(candidates.stream().map(StoredObjectKey::value).toList());
    return candidates.stream().filter(key -> !referenced.contains(key.value())).toList();
  }
}
