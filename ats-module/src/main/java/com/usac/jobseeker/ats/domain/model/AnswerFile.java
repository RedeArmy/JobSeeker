package com.usac.jobseeker.ats.domain.model;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.common.domain.rules.FileType;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Un archivo que el candidato subió para responder una pregunta de archivo (BR-APPQ-01, ADR-0021).
 * Nace sin postulación: se sube antes de enviar el formulario y se **vincula** a una sola
 * postulación al usarlo. El objeto en el almacén es inmutable; aquí solo se guarda de quién es,
 * cómo se muestra y si ya se borró (BR-DATA-05).
 *
 * @param objectKey la clave aleatoria en el almacén; nunca se devuelve por la API
 * @param displayName el nombre saneado con que se muestra y se descarga; puede ser dato personal
 * @param application la postulación a la que se vinculó, o nulo mientras no se use
 * @param erased el titular fue anonimizado y el objeto se pidió borrar
 */
public record AnswerFile(
    UUID id,
    AccountId owner,
    String objectKey,
    String displayName,
    FileType type,
    long sizeBytes,
    String sha256,
    Instant uploadedAt,
    ApplicationId application,
    boolean erased) {

  public AnswerFile {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(owner, "owner");
    Objects.requireNonNull(objectKey, "objectKey");
    Objects.requireNonNull(displayName, "displayName");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(sha256, "sha256");
    Objects.requireNonNull(uploadedAt, "uploadedAt");
  }

  public boolean attached() {
    return application != null;
  }
}
