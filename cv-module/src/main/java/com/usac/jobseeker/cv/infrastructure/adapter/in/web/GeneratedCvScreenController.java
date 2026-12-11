package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import static com.usac.jobseeker.cv.infrastructure.adapter.in.web.WebInputs.caller;

import com.usac.jobseeker.common.domain.error.FileRejectedException;
import com.usac.jobseeker.cv.application.usecase.generatemycv.GenerateMyCvUseCase;
import com.usac.jobseeker.cv.application.usecase.savegeneratedcv.SaveGeneratedCvUseCase;
import java.security.Principal;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;

/**
 * Los botones de «mi CV generado» en la pantalla del CV: descargar el PDF y guardarlo como versión.
 * Navegaciones normales con redirección a la pantalla del CV, que lee el resultado de un código
 * fijo en la URL; nunca se refleja lo que llegó.
 */
@Controller
public class GeneratedCvScreenController {

  private static final String BASE = "/app/candidate-cv/generated";
  private static final String PAGE = "redirect:/app/candidate-cv";

  private final GenerateMyCvUseCase generate;
  private final SaveGeneratedCvUseCase save;

  public GeneratedCvScreenController(GenerateMyCvUseCase generate, SaveGeneratedCvUseCase save) {
    this.generate = generate;
    this.save = save;
  }

  @GetMapping(BASE)
  ResponseEntity<byte[]> download(Principal principal) {
    return GeneratedCvController.pdf(generate.execute(caller(principal)));
  }

  @PostMapping(BASE)
  String saveAsVersion(Principal principal) {
    save.execute(caller(principal));
    return PAGE + "?generated=ok";
  }

  // Tope o tamaño: se vuelve a la pantalla del CV con un código que ella traduce a texto.
  @ExceptionHandler(FileRejectedException.class)
  String rejected(FileRejectedException failure) {
    return PAGE
        + "?generated="
        + (failure.reason() == FileRejectedException.Reason.LIMIT_REACHED ? "limit" : "rejected");
  }
}
