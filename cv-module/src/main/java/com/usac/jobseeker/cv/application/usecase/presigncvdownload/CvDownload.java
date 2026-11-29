package com.usac.jobseeker.cv.application.usecase.presigncvdownload;

import java.net.URI;
import java.util.Objects;

/**
 * La respuesta a una descarga: la URL firmada, o por qué no la hay. Distinguir la borrada de la
 * inexistente es lo que permite a `ats` responder `410` cuando el titular eliminó su cuenta
 * (BR-DATA-05) y `404` cuando la versión nunca existió.
 */
public sealed interface CvDownload {

  /** La URL firmada, de vida corta (ADR-0021 §3). Es un secreto al portador: nunca se registra. */
  record Available(URI url) implements CvDownload {
    public Available {
      Objects.requireNonNull(url, "url");
    }
  }

  /** La versión existió y se borró al anonimizar al candidato. */
  record Deleted() implements CvDownload {}

  /** La versión no existe, o es de otro perfil. */
  record NotFound() implements CvDownload {}
}
