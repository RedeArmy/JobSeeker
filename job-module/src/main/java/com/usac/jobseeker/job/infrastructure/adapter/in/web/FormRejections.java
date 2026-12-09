package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import org.springframework.http.HttpStatus;
import org.springframework.ui.Model;
import org.springframework.validation.BindException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Los rechazos que comparten las pantallas de gestión de vacantes: solo se reemplaza la zona de
 * avisos, para no perder lo que la persona había escrito. Cada controlador los hereda en vez de
 * repetirlos; los que son propios de una pantalla se declaran en ella.
 */
interface FormRejections {

  @ExceptionHandler(ValidationFailedException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  default String invalid(ValidationFailedException failure, Model model) {
    return JobMessages.rejected(model, JobMessages.describe(failure.violations()));
  }

  /** Un número o una opción que no se puede leer. */
  @ExceptionHandler(BindException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  default String unreadable(Model model) {
    return JobMessages.rejected(model, JobMessages.UNREADABLE_FORM);
  }

  @ExceptionHandler(StaleStateException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  default String stale(Model model) {
    return JobMessages.rejected(model, JobMessages.STALE_POSTING);
  }
}
