package com.usac.jobseeker.ats.application.usecase.uploadanswerfile;

import com.usac.jobseeker.ats.application.support.ActorCapabilityPort;
import com.usac.jobseeker.ats.application.support.AnswerFileStorePort;
import com.usac.jobseeker.ats.domain.model.AnswerFile;
import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.storage.FilePurpose;
import com.usac.jobseeker.common.application.storage.MalwareScanPort;
import com.usac.jobseeker.common.application.storage.MalwareScanPort.ScanVerdict;
import com.usac.jobseeker.common.application.storage.ObjectStoragePort;
import com.usac.jobseeker.common.application.storage.StoredObjectKey;
import com.usac.jobseeker.common.domain.error.FileRejectedException;
import com.usac.jobseeker.common.domain.error.FileRejectedException.Reason;
import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.UpstreamUnavailableException;
import com.usac.jobseeker.common.domain.rules.FileContentRules;
import com.usac.jobseeker.common.domain.rules.FileType;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionOperations;

public class UploadAnswerFileService implements UploadAnswerFileUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(UploadAnswerFileService.class);
  private static final String USE_CASE = "upload_answer_file";

  // ADR-0021 §4: PDF, DOCX, PNG y JPEG (sin macros ni nada ejecutable); el tipo sale del contenido.
  private static final Set<FileType> ACCEPTED =
      EnumSet.of(FileType.PDF, FileType.DOCX, FileType.PNG, FileType.JPEG);

  /** Las piezas que tocan el exterior, agrupadas para que el constructor siga siendo legible. */
  public record Sources(
      AnswerFileStorePort files,
      ObjectStoragePort storage,
      MalwareScanPort scanner,
      TransactionOperations transactions) {

    public Sources {
      Objects.requireNonNull(files, "files");
      Objects.requireNonNull(storage, "storage");
      Objects.requireNonNull(scanner, "scanner");
      Objects.requireNonNull(transactions, "transactions");
    }
  }

  private final ActorCapabilityPort capabilities;
  private final Sources sources;
  private final AnswerFilePolicy policy;
  private final UseCaseMetricsPort metrics;
  private final Supplier<UUID> ids;
  private final Clock clock;

  public UploadAnswerFileService(
      ActorCapabilityPort capabilities,
      Sources sources,
      AnswerFilePolicy policy,
      UseCaseMetricsPort metrics,
      Supplier<UUID> ids,
      Clock clock) {
    this.capabilities = Objects.requireNonNull(capabilities, "capabilities");
    this.sources = Objects.requireNonNull(sources, "sources");
    this.policy = Objects.requireNonNull(policy, "policy");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  // Sin transacción hasta el alta (TD-044): el escaneo y la subida tardan hasta sus tiempos de
  // espera y no deben retener una conexión del pool. Un fallo tras el `put` deja un objeto sin
  // referencia: se borra y se relanza tal cual; si el borrado también falla, lo recoge la
  // reconciliación (ADR-0021 §2).
  @Override
  @SuppressWarnings("PMD.AvoidCatchingGenericException")
  public AnswerFileView execute(UploadAnswerFileCommand command) {
    if (!capabilities.isCandidate(command.candidate())) {
      metrics.count(USE_CASE, "forbidden");
      throw new ForbiddenCapabilityException();
    }
    byte[] content = command.content();
    if (content.length > policy.maxBytes()) {
      throw rejected(Reason.TOO_LARGE, "too_large");
    }
    FileType type =
        FileContentRules.detect(content)
            .filter(ACCEPTED::contains)
            .orElseThrow(() -> rejected(Reason.UNSUPPORTED_TYPE, "unsupported_type"));
    if (sources.files().countUnattached(command.candidate()) >= policy.maxPending()) {
      throw rejected(Reason.LIMIT_REACHED, "limit_reached");
    }
    scan(content);
    StoredObjectKey key = put(content, type);
    AnswerFile file =
        new AnswerFile(
            ids.get(),
            command.candidate(),
            key.value(),
            FileContentRules.displayName(command.originalName(), type),
            type,
            content.length,
            sha256(content),
            clock.instant(),
            null,
            false);
    try {
      sources.transactions().executeWithoutResult(status -> sources.files().insert(file));
    } catch (RuntimeException e) {
      discard(key);
      throw e;
    }
    metrics.count(USE_CASE, "uploaded");
    LOG.info("event=answer_file_uploaded outcome=uploaded Archivo de respuesta guardado");
    return AnswerFileView.of(file);
  }

  private void scan(byte[] content) {
    try {
      ScanVerdict verdict = sources.scanner().scan(content);
      if (verdict instanceof ScanVerdict.Infected(String signature)) {
        LOG.warn(
            "event=answer_file_rejected outcome=malware signature={} Se rechazó un archivo con"
                + " malware",
            signature);
        throw rejected(Reason.MALWARE_DETECTED, "malware");
      }
    } catch (UpstreamUnavailableException e) {
      metrics.count(USE_CASE, "unavailable");
      throw e;
    }
  }

  private StoredObjectKey put(byte[] content, FileType type) {
    try {
      return sources.storage().put(FilePurpose.ANSWER, content, type);
    } catch (UpstreamUnavailableException e) {
      metrics.count(USE_CASE, "unavailable");
      throw e;
    }
  }

  private void discard(StoredObjectKey key) {
    try {
      sources.storage().delete(key);
    } catch (UpstreamUnavailableException _) {
      LOG.warn("event=answer_file_orphan_object No se pudo borrar un objeto de un alta fallida");
    }
  }

  private FileRejectedException rejected(Reason reason, String outcome) {
    metrics.count(USE_CASE, outcome);
    return new FileRejectedException(reason);
  }

  private static String sha256(byte[] content) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
    } catch (NoSuchAlgorithmException e) {
      // Toda JVM está obligada a ofrecer SHA-256: esto no puede pasar.
      throw new IllegalStateException(e);
    }
  }
}
