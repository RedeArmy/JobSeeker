package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static com.usac.jobseeker.common.infrastructure.web.RequestInputs.uuidOrNotFound;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.caller;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.postingId;

import com.usac.jobseeker.job.application.support.RecruiterProfileView;
import com.usac.jobseeker.job.application.usecase.getrecruiterprofile.GetRecruiterProfileUseCase;
import java.security.Principal;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Las pantallas del perfil público del reclutador (BR-ACCT-08): la tarjeta que la pantalla de la
 * vacante pide al cargar y la página completa. La tarjeta es un fragmento aparte: con la bandera
 * apagada o sin perfil responde `404` y la vacante no muestra nada.
 */
@Controller
public class RecruiterPublicScreenController {

  private final GetRecruiterProfileUseCase profiles;

  public RecruiterPublicScreenController(GetRecruiterProfileUseCase profiles) {
    this.profiles = profiles;
  }

  @GetMapping("/app/jobs/{id}/recruiter")
  String card(Principal principal, @PathVariable("id") String id, Model model) {
    return show(
        model, profiles.ofPosting(caller(principal), postingId(id)), "job/recruiter :: card");
  }

  @GetMapping("/app/recruiters/{publicId}")
  String page(Principal principal, @PathVariable("publicId") String publicId, Model model) {
    return show(
        model, profiles.byPublicId(caller(principal), uuidOrNotFound(publicId)), "job/recruiter");
  }

  @GetMapping("/app/recruiters/{publicId}/photo")
  ResponseEntity<byte[]> photo(Principal principal, @PathVariable("publicId") String publicId) {
    return RecruiterPublicController.image(
        profiles.photo(caller(principal), uuidOrNotFound(publicId)));
  }

  private static String show(Model model, RecruiterProfileView view, String template) {
    model.addAttribute("r", view);
    return template;
  }
}
