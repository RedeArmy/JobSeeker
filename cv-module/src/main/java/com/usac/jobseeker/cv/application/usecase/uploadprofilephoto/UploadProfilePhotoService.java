package com.usac.jobseeker.cv.application.usecase.uploadprofilephoto;

import com.usac.jobseeker.common.application.observability.UseCaseMetricsPort;
import com.usac.jobseeker.common.application.outbox.DomainEventPublisherPort;
import com.usac.jobseeker.common.application.storage.FileIntake;
import com.usac.jobseeker.common.application.storage.FilePurpose;
import com.usac.jobseeker.common.application.storage.StoredObjectKey;
import com.usac.jobseeker.common.domain.error.FileRejectedException;
import com.usac.jobseeker.common.domain.error.FileRejectedException.Reason;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.rules.FileContentRules;
import com.usac.jobseeker.common.domain.rules.FileType;
import com.usac.jobseeker.cv.application.support.FileDeletionRequests;
import com.usac.jobseeker.cv.application.support.Stamp;
import com.usac.jobseeker.cv.application.usecase.getmyprofilephoto.ProfilePhotoView;
import com.usac.jobseeker.cv.application.usecase.uploadprofilephoto.PhotoProcessorPort.ProcessedPhoto;
import com.usac.jobseeker.cv.application.usecase.uploadprofilephoto.ProfilePhotoStorePort.PhotoSlot;
import com.usac.jobseeker.cv.domain.event.ProfileUpdated;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Se registra como bean en `infrastructure.config` (ADR-0015, ARCH-02). El orden protege al
 * decodificador de imágenes: el antivirus revisa el archivo **original** antes de abrirlo, y solo
 * después se decodifica y se re-codifica (`tdd/cv-module.md` §10.8). La foto anterior se borra por
 * la bandeja en la misma transacción, así que si el alta falla la anterior sigue ahí.
 *
 * <p>La foto es del perfil profesional, común a todas las capacidades de la cuenta (ADR-0008): no
 * exige la de candidato, solo tener perfil.
 */
public class UploadProfilePhotoService implements UploadProfilePhotoUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(UploadProfilePhotoService.class);
  private static final String USE_CASE = "upload_profile_photo";

  /** Lo que se acepta como foto (ADR-0021 §4, decisión R2). */
  private static final Set<FileType> ACCEPTED = Set.of(FileType.PNG, FileType.JPEG);

  private final ProfilePhotoSources sources;
  private final ProfilePhotoPolicy policy;
  private final DomainEventPublisherPort events;
  private final UseCaseMetricsPort metrics;
  private final FileIntake intake;
  private final Stamp stamp;

  public UploadProfilePhotoService(
      ProfilePhotoSources sources,
      ProfilePhotoPolicy policy,
      DomainEventPublisherPort events,
      UseCaseMetricsPort metrics,
      Stamp stamp) {
    this.sources = Objects.requireNonNull(sources, "sources");
    this.policy = Objects.requireNonNull(policy, "policy");
    this.events = Objects.requireNonNull(events, "events");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.intake = new FileIntake(sources.storage(), sources.scanner(), metrics, USE_CASE);
    this.stamp = Objects.requireNonNull(stamp, "stamp");
  }

  // TD-044: sin transacción hasta el alta, como el CV. El escaneo, la re-codificación y la subida
  // no
  // retienen una conexión del pool; solo el cambio de foto y su evento van en una transacción
  // corta.
  // Cualquier fallo tras el `put` deja un objeto sin referencia: se borra y se relanza tal cual.
  @Override
  @SuppressWarnings("PMD.AvoidCatchingGenericException")
  public ProfilePhotoView execute(UploadProfilePhotoCommand command) {
    if (sources.photos().find(command.accountId()).isEmpty()) {
      metrics.count(USE_CASE, "no_profile");
      throw new NotFoundException();
    }
    byte[] content = command.content();
    if (content.length > policy.maxBytes()) {
      throw intake.rejected(Reason.TOO_LARGE, "too_large");
    }
    FileType type =
        FileContentRules.detect(content)
            .filter(ACCEPTED::contains)
            .orElseThrow(() -> intake.rejected(Reason.UNSUPPORTED_TYPE, "unsupported_type"));
    intake.scan(
        content,
        signature ->
            LOG.warn(
                "event=profile_photo_rejected outcome=malware signature={} Se rechazó una foto con malware",
                signature));
    ProcessedPhoto processed = process(content, type);
    StoredObjectKey key = intake.put(FilePurpose.PHOTO, processed.content(), processed.type());
    try {
      sources.transactions().executeWithoutResult(status -> replace(command, key, processed));
      metrics.count(USE_CASE, "uploaded");
      LOG.info("event=profile_photo_uploaded Foto de perfil guardada");
      return new ProfilePhotoView(processed.type().name(), tagOf(key.value()));
    } catch (RuntimeException e) {
      intake.discard(
          key,
          () ->
              LOG.warn(
                  "event=profile_photo_orphan_object No se pudo borrar un objeto de un alta fallida"));
      throw e;
    }
  }

  // La transacción corta: bloquea el perfil, cambia la foto y pide borrar la anterior, que solo se
  // borra si esta transacción confirma (por la bandeja, ADR-0021 §6).
  private void replace(
      UploadProfilePhotoCommand command, StoredObjectKey key, ProcessedPhoto photo) {
    PhotoSlot slot = sources.photos().lock(command.accountId()).orElseThrow(NotFoundException::new);
    sources.photos().set(slot.profileId(), key.value(), photo.type());
    if (slot.hasPhoto()) {
      FileDeletionRequests.request(
          events,
          stamp,
          ProfileUpdated.AGGREGATE_TYPE,
          slot.profileId().value(),
          slot.version(),
          List.of(new StoredObjectKey(slot.key())));
    }
  }

  /**
   * Una etiqueta corta derivada de la clave aleatoria: cambia con cada foto y no dice de quién es.
   */
  public static String tagOf(String key) {
    return key.substring(key.length() - 12);
  }

  private ProcessedPhoto process(byte[] content, FileType type) {
    try {
      return sources.processor().process(content, type);
    } catch (FileRejectedException e) {
      metrics.count(USE_CASE, "unreadable_image");
      throw e;
    }
  }
}
