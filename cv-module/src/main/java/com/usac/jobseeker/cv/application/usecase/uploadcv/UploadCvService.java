package com.usac.jobseeker.cv.application.usecase.uploadcv;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.storage.FileIntake;
import com.usac.jobseeker.common.application.storage.FilePurpose;
import com.usac.jobseeker.common.application.storage.StoredObjectKey;
import com.usac.jobseeker.common.domain.error.FileRejectedException.Reason;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.rules.FileContentRules;
import com.usac.jobseeker.common.domain.rules.FileType;
import com.usac.jobseeker.cv.application.support.CandidateChange;
import com.usac.jobseeker.cv.application.support.Stamp;
import com.usac.jobseeker.cv.application.usecase.getmycv.CvFileView;
import com.usac.jobseeker.cv.application.usecase.savecandidateprofile.CandidateProfileStorePort;
import com.usac.jobseeker.cv.domain.model.CandidateProfile;
import com.usac.jobseeker.cv.domain.model.CvFile;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). El orden es el de
 * `tdd/cv-module.md` §10.7: lo barato y lo que no necesita servicios externos primero, el escaneo
 * antes de guardar (nada sin escanear llega al almacén, ADR-0021 §2) y el alta bajo el bloqueo del
 * perfil, que hace exacto el tope de versiones.
 *
 * <p>Ni el log ni la métrica llevan el nombre del archivo ni la cuenta (BR-DATA-01); la firma del
 * antivirus sí va al log, porque identifica la amenaza y no a la persona.
 */
public class UploadCvService implements UploadCvUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(UploadCvService.class);
  private static final String USE_CASE = "upload_cv";

  private final CandidateChange change;
  private final CandidateProfileStorePort profiles;
  private final CvFileStorePort files;
  private final FileIntake intake;
  private final TransactionOperations transactions;
  private final CvFilePolicy policy;
  private final UseCaseMetricsPort metrics;
  private final Stamp stamp;

  public UploadCvService(
      CandidateChange change,
      CvFileSources sources,
      CvFilePolicy policy,
      UseCaseMetricsPort metrics,
      Stamp stamp) {
    this.change = Objects.requireNonNull(change, "change");
    Objects.requireNonNull(sources, "sources");
    this.profiles = sources.profiles();
    this.files = sources.files();
    this.transactions = sources.transactions();
    this.policy = Objects.requireNonNull(policy, "policy");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.intake = new FileIntake(sources.storage(), sources.scanner(), metrics, USE_CASE);
    this.stamp = Objects.requireNonNull(stamp, "stamp");
  }

  // TD-044: sin transacción hasta el alta. El escaneo y la subida tardan hasta sus tiempos de
  // espera
  // y no deben retener una conexión del pool; las lecturas previas son de autocommit, y el tope se
  // vuelve a comprobar dentro de la transacción corta, con el perfil bloqueado.
  // Cualquier fallo tras el `put` deja un objeto sin referencia: se borra y se relanza tal cual.
  @Override
  @SuppressWarnings("PMD.AvoidCatchingGenericException")
  public CvFileView execute(UploadCvCommand command) {
    change.requireCandidate(USE_CASE, command.accountId());
    CandidateProfile profile =
        profiles.findByAccountId(command.accountId()).orElseThrow(this::notFound);
    byte[] content = command.content();
    if (content.length > policy.maxBytes()) {
      throw intake.rejected(Reason.TOO_LARGE, "too_large");
    }
    FileType type =
        FileContentRules.detect(content)
            .filter(CvFile.ACCEPTED_TYPES::contains)
            .orElseThrow(() -> intake.rejected(Reason.UNSUPPORTED_TYPE, "unsupported_type"));
    String sha256 = FileContentRules.sha256(content);
    Optional<CvFile> current = files.current(profile.id());
    if (current.isPresent() && current.get().sha256().equals(sha256)) {
      metrics.count(USE_CASE, "unchanged");
      return CvFileView.of(current.get());
    }
    if (files.count(profile.id()) >= policy.maxVersions()) {
      throw intake.rejected(Reason.LIMIT_REACHED, "limit_reached");
    }
    intake.scan(
        content,
        signature ->
            LOG.warn(
                "event=cv_rejected outcome=malware signature={} Se rechazó un CV con malware",
                signature));
    StoredObjectKey key = intake.put(FilePurpose.CV, content, type);
    try {
      CvFile stored =
          Objects.requireNonNull(
              transactions.execute(
                  status -> register(profile, key, command.originalName(), type, content, sha256)));
      metrics.count(USE_CASE, "uploaded");
      LOG.info("event=cv_uploaded outcome=uploaded Versión del CV guardada");
      return CvFileView.of(stored);
    } catch (RuntimeException e) {
      intake.discard(
          key,
          () -> LOG.warn("event=cv_orphan_object No se pudo borrar un objeto de un alta fallida"));
      throw e;
    }
  }

  // El tope se vuelve a comprobar bajo el bloqueo: otra subida pudo llegar mientras se escaneaba.
  private CvFile register(
      CandidateProfile profile,
      StoredObjectKey key,
      String originalName,
      FileType type,
      byte[] content,
      String sha256) {
    files.lockProfile(profile.id());
    if (files.count(profile.id()) >= policy.maxVersions()) {
      throw intake.rejected(Reason.LIMIT_REACHED, "limit_reached");
    }
    CvFile file =
        new CvFile(
            stamp.ids().get(),
            profile.id(),
            key.value(),
            FileContentRules.displayName(originalName, type),
            type,
            content.length,
            sha256,
            true,
            stamp.clock().instant());
    files.insertCurrent(file);
    return file;
  }

  private NotFoundException notFound() {
    metrics.count(USE_CASE, "no_profile");
    return new NotFoundException();
  }
}
