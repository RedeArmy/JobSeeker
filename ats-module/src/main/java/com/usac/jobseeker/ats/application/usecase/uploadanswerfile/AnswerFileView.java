package com.usac.jobseeker.ats.application.usecase.uploadanswerfile;

import com.usac.jobseeker.ats.domain.model.AnswerFile;
import java.time.Instant;
import java.util.UUID;

/**
 * Lo que se sabe de un archivo de respuesta, sin la clave del almacén ni una URL: la descarga se
 * pide aparte y se autoriza cada vez (ADR-0021 §3). Solo tipos simples: la consume `tracker`
 * (ARCH-04).
 *
 * @param id lo que se envía como valor de la respuesta
 * @param mediaType el tipo real detectado por su contenido
 * @param erased el titular fue anonimizado: se muestra «archivo eliminado por el titular»
 */
public record AnswerFileView(
    UUID id, String name, String mediaType, long sizeBytes, Instant uploadedAt, boolean erased) {

  public static AnswerFileView of(AnswerFile file) {
    return new AnswerFileView(
        file.id(),
        file.displayName(),
        file.type().mediaType(),
        file.sizeBytes(),
        file.uploadedAt(),
        file.erased());
  }
}
