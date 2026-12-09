package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import com.usac.jobseeker.common.domain.error.FileRejectedException;
import com.usac.jobseeker.common.domain.error.UpstreamUnavailableException;
import org.springframework.http.HttpStatus;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Los rechazos de un archivo subido junto con un formulario (BR-APPQ-01, ADR-0021): las pantallas
 * que lo aceptan los heredan en vez de repetirlos. Cada una dice en qué zona de su página se
 * muestran los avisos.
 */
interface UploadRejections {

  /** Pone el aviso en la zona de errores de la página y devuelve ese fragmento. */
  String error(Model model, String message);

  @ExceptionHandler(FileRejectedException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  default String fileRejected(FileRejectedException rejected, Model model) {
    return error(model, AnswerUploads.message(rejected));
  }

  // ADR-0021 §7: sin almacén o sin antivirus no se acepta nada; se puede reintentar.
  @ExceptionHandler(UpstreamUnavailableException.class)
  @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
  default String storageDown(Model model) {
    return error(model, AnswerUploads.STORAGE_DOWN);
  }
}
