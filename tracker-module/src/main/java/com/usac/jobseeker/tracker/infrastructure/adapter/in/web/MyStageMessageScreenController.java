package com.usac.jobseeker.tracker.infrastructure.adapter.in.web;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.tracker.application.usecase.getmystagemessage.GetMyStageMessageQuery;
import com.usac.jobseeker.tracker.application.usecase.getmystagemessage.GetMyStageMessageUseCase;
import java.security.Principal;
import java.util.UUID;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * El mensaje del reclutador para la columna de mi postulación (REQ-R-06), cargado en el detalle con
 * `hx-get`. El texto lo escribe un tercero: se pinta con `th:text`, nunca como HTML.
 */
@Controller
public class MyStageMessageScreenController {

  private final GetMyStageMessageUseCase get;

  public MyStageMessageScreenController(GetMyStageMessageUseCase get) {
    this.get = get;
  }

  @GetMapping("/app/applications/{id}/stage-message")
  String message(Principal principal, @PathVariable("id") String id, Model model) {
    model.addAttribute(
        "message",
        get.execute(
                new GetMyStageMessageQuery(
                    new AccountId(UUID.fromString(principal.getName())), uuid(id)))
            .orElse(null));
    return "tracker/stage-message :: section";
  }

  private static UUID uuid(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }
}
