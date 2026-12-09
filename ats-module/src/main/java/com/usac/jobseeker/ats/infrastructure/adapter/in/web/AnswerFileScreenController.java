package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import com.usac.jobseeker.ats.application.usecase.downloadanswerfile.DownloadAnswerFileQuery;
import com.usac.jobseeker.ats.application.usecase.downloadanswerfile.DownloadAnswerFileUseCase;
import com.usac.jobseeker.common.domain.error.GoneException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.UpstreamUnavailableException;
import com.usac.jobseeker.common.domain.model.AccountId;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Descarga desde las pantallas del archivo con que se respondió una pregunta (ADR-0021 §3). Una
 * sola ruta para ambos lados: el caso de uso decide si quien la pide es el candidato o quien
 * gestiona la vacante. Redirige a una URL firmada de 5 minutos, nunca sirve el contenido.
 */
@Controller
public class AnswerFileScreenController {

  private static final String NOT_FOUND_VIEW = "ats/not-found";

  private final DownloadAnswerFileUseCase download;

  public AnswerFileScreenController(DownloadAnswerFileUseCase download) {
    this.download = download;
  }

  @GetMapping("/app/applications/{id}/answer-files/{fileId}/download")
  ResponseEntity<Void> file(
      Principal principal, @PathVariable("id") String id, @PathVariable("fileId") String fileId) {
    var url =
        download.execute(
            new DownloadAnswerFileQuery(
                new AccountId(UUID.fromString(principal.getName())),
                uuidOrNotFound(id),
                uuidOrNotFound(fileId)));
    return ResponseEntity.status(HttpStatus.FOUND)
        .location(url)
        .cacheControl(CacheControl.noStore())
        .build();
  }

  @ExceptionHandler(NotFoundException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  String notFound() {
    return NOT_FOUND_VIEW;
  }

  @ExceptionHandler(GoneException.class)
  @ResponseStatus(HttpStatus.GONE)
  String gone() {
    return NOT_FOUND_VIEW;
  }

  @ExceptionHandler(UpstreamUnavailableException.class)
  @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
  String unavailable() {
    return NOT_FOUND_VIEW;
  }

  private static UUID uuidOrNotFound(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }
}
