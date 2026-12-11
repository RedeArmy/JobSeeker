package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import static com.usac.jobseeker.cv.infrastructure.adapter.in.web.WebInputs.caller;

import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.cv.application.usecase.getmyrecruiterprofile.GetMyRecruiterProfileUseCase;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.RecruiterProfileView;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.SaveRecruiterProfileCommand;
import com.usac.jobseeker.cv.application.usecase.saverecruiterprofile.SaveRecruiterProfileUseCase;
import java.security.Principal;
import java.util.Arrays;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * La pantalla de empresa y especialización del reclutador (BR-ACCT-07). Las áreas se escriben una
 * por línea. Un error se traduce a un texto propio y nunca se refleja lo que llegó (BR-DATA-01).
 */
@Controller
public class RecruiterProfileScreenController {

  private static final String VIEW = "cv/recruiter-profile";
  private static final String ROUTE = "/app/recruiter-profile";

  private final GetMyRecruiterProfileUseCase get;
  private final SaveRecruiterProfileUseCase saver;

  public RecruiterProfileScreenController(
      GetMyRecruiterProfileUseCase get, SaveRecruiterProfileUseCase saver) {
    this.get = get;
    this.saver = saver;
  }

  @GetMapping(ROUTE)
  String page(Principal principal, Model model) {
    return fill(model, get.execute(caller(principal)), null, null);
  }

  @PostMapping(ROUTE)
  String save(
      Principal principal,
      @RequestParam(name = "company", required = false) String company,
      @RequestParam(name = "specializations", required = false) String specializations,
      @RequestParam(name = "version", required = false, defaultValue = "0") long version,
      Model model) {
    List<String> areas =
        specializations == null ? List.of() : Arrays.asList(specializations.split("\\R"));
    try {
      RecruiterProfileView saved =
          saver.execute(
              new SaveRecruiterProfileCommand(caller(principal), company, areas, version));
      return fill(model, saved, "Guardado.", null);
    } catch (ValidationFailedException _) {
      return fill(
          model,
          get.execute(caller(principal)),
          null,
          "Revisa los datos: la empresa admite hasta 120 caracteres y hasta 8 áreas de 40, sin repetirse.");
    } catch (StaleStateException _) {
      return fill(
          model,
          get.execute(caller(principal)),
          null,
          "Otra edición se guardó antes. Mostramos lo último; vuelve a hacer tu cambio.");
    }
  }

  private static String fill(Model model, RecruiterProfileView view, String notice, String error) {
    model.addAttribute("company", view.company());
    model.addAttribute("areas", String.join("\n", view.specializations()));
    model.addAttribute("version", view.version());
    model.addAttribute("notice", notice);
    model.addAttribute("error", error);
    return VIEW;
  }
}
