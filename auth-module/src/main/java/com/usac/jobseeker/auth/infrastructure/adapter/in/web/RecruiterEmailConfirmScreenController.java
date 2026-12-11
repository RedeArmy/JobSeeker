package com.usac.jobseeker.auth.infrastructure.adapter.in.web;

import static com.usac.jobseeker.auth.infrastructure.adapter.in.web.AccountIds.caller;

import com.usac.jobseeker.auth.application.usecase.confirmrecruiteremailverification.ConfirmRecruiterEmailVerificationCommand;
import com.usac.jobseeker.auth.application.usecase.confirmrecruiteremailverification.ConfirmRecruiterEmailVerificationUseCase;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * A donde lleva el enlace del correo de verificación (ADR-0029 enmienda 1). El `GET` solo muestra
 * un botón y **no cambia nada**: un revisor de enlaces del correo que lo abra no verifica a nadie.
 * Confirmar es un `POST` con la sesión y la protección contra CSRF de la misma cuenta. La ficha no
 * se refleja en la respuesta y todo rechazo se ve igual.
 */
@Controller
public class RecruiterEmailConfirmScreenController {

  /** La ruta del enlace; el compositor del correo la usa para que no pueda separarse de la real. */
  public static final String PATH = "/app/recruiter-verification/confirm";

  private final ConfirmRecruiterEmailVerificationUseCase confirmation;

  public RecruiterEmailConfirmScreenController(ConfirmRecruiterEmailVerificationUseCase confirm) {
    this.confirmation = confirm;
  }

  @GetMapping(PATH)
  String page(@RequestParam(name = "t", required = false) String token, Model model) {
    model.addAttribute("token", token == null ? "" : token);
    return "auth/recruiter-email-confirm";
  }

  @PostMapping(PATH)
  String confirm(
      Principal principal, @RequestParam(name = "t", required = false) String token, Model model) {
    boolean verified =
        confirmation.execute(
            new ConfirmRecruiterEmailVerificationCommand(caller(principal), token));
    model.addAttribute("verified", verified);
    return "auth/recruiter-email-confirmed";
  }

  @ExceptionHandler(NotFoundException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  String invalid() {
    return "auth/recruiter-email-invalid";
  }
}
