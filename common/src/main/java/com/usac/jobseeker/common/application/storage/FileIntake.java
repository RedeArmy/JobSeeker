package com.usac.jobseeker.common.application.storage;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.storage.MalwareScanPort.ScanVerdict;
import com.usac.jobseeker.common.domain.error.FileRejectedException;
import com.usac.jobseeker.common.domain.error.FileRejectedException.Reason;
import com.usac.jobseeker.common.domain.error.UpstreamUnavailableException;
import com.usac.jobseeker.common.domain.rules.FileType;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Los pasos comunes de todo caso de uso que recibe un archivo (ADR-0021): escanear antes de
 * guardar, guardar y, si el alta falla después, borrar el objeto. Cada caso de uso decide el orden
 * y lo que valida; aquí vive solo lo que no cambia, para que los tres que suben archivos (CV, foto
 * y respuestas) traten igual un antivirus caído o un objeto huérfano.
 *
 * <p>`common` solo depende del JDK (ARCH-11): lo que hay que registrar lo aporta quien llama, con
 * sus propios mensajes. La métrica no lleva el nombre del archivo ni la cuenta (BR-DATA-01).
 */
public final class FileIntake {

  private static final String UNAVAILABLE = "unavailable";

  private final ObjectStoragePort storage;
  private final MalwareScanPort scanner;
  private final UseCaseMetricsPort metrics;
  private final String useCase;

  /**
   * @param useCase nombre del caso de uso en la métrica, p. ej. `upload_cv`
   */
  public FileIntake(
      ObjectStoragePort storage,
      MalwareScanPort scanner,
      UseCaseMetricsPort metrics,
      String useCase) {
    this.storage = Objects.requireNonNull(storage, "storage");
    this.scanner = Objects.requireNonNull(scanner, "scanner");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.useCase = Objects.requireNonNull(useCase, "useCase");
  }

  /** Cuenta el motivo del rechazo y devuelve la excepción para que quien llama la lance. */
  public FileRejectedException rejected(Reason reason, String outcome) {
    metrics.count(useCase, outcome);
    return new FileRejectedException(reason);
  }

  /**
   * Sin veredicto (antivirus caído) no se acepta nada: la falla sube tal cual (ADR-0021 §7).
   *
   * @param onInfected recibe la firma del antivirus, que identifica la amenaza y no a la persona
   */
  public void scan(byte[] content, Consumer<String> onInfected) {
    try {
      ScanVerdict verdict = scanner.scan(content);
      if (verdict instanceof ScanVerdict.Infected(String signature)) {
        onInfected.accept(signature);
        throw rejected(Reason.MALWARE_DETECTED, "malware");
      }
    } catch (UpstreamUnavailableException e) {
      metrics.count(useCase, UNAVAILABLE);
      throw e;
    }
  }

  public StoredObjectKey put(FilePurpose purpose, byte[] content, FileType type) {
    try {
      return storage.put(purpose, content, type);
    } catch (UpstreamUnavailableException e) {
      metrics.count(useCase, UNAVAILABLE);
      throw e;
    }
  }

  // Best effort: si el alta falló, el objeto no lo referencia nadie. Si el borrado también falla,
  // queda huérfano hasta la reconciliación periódica (ADR-0021 §2); el error original es el que
  // importa a quien llama.
  public void discard(StoredObjectKey key, Runnable onOrphan) {
    try {
      storage.delete(key);
    } catch (UpstreamUnavailableException _) {
      onOrphan.run();
    }
  }
}
