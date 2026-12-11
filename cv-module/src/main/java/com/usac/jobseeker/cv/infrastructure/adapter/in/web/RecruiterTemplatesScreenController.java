package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import static com.usac.jobseeker.cv.infrastructure.adapter.in.web.RecruiterTemplatesController.templateId;
import static com.usac.jobseeker.cv.infrastructure.adapter.in.web.WebInputs.caller;

import com.usac.jobseeker.common.domain.error.FileRejectedException;
import com.usac.jobseeker.common.domain.error.StaleStateException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.cv.application.usecase.listrecruitertemplates.ListRecruiterTemplatesUseCase;
import com.usac.jobseeker.cv.application.usecase.managerecruitertemplates.ManageRecruiterTemplatesCommand;
import com.usac.jobseeker.cv.application.usecase.managerecruitertemplates.ManageRecruiterTemplatesUseCase;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

/**
 * La pantalla de plantillas de marca (BR-CVGEN-01). Formularios normales con redirección: la lista
 * se vuelve a leer completa. Un error viaja como código fijo en la URL y la pantalla lo traduce a
 * su propio texto, nunca refleja lo que llegó (BR-DATA-01).
 */
@Controller
public class RecruiterTemplatesScreenController {

  private static final String ROUTE = "/app/recruiter-templates";
  private static final String REDIRECT = "redirect:" + ROUTE;

  private final ListRecruiterTemplatesUseCase list;
  private final ManageRecruiterTemplatesUseCase manage;

  public RecruiterTemplatesScreenController(
      ListRecruiterTemplatesUseCase list, ManageRecruiterTemplatesUseCase manage) {
    this.list = list;
    this.manage = manage;
  }

  @GetMapping(ROUTE)
  String page(
      Principal principal,
      @RequestParam(name = "error", required = false) String error,
      Model model) {
    model.addAttribute("templates", list.execute(caller(principal)));
    model.addAttribute("error", message(error));
    return "cv/recruiter-templates";
  }

  @PostMapping(ROUTE)
  String create(
      Principal principal,
      @RequestParam(name = "name", required = false) String name,
      @RequestParam(name = "displayName", required = false) String displayName,
      @RequestParam(name = "primaryColor", required = false) String primary,
      @RequestParam(name = "secondaryColor", required = false) String secondary,
      @RequestParam(name = "footer", required = false) String footer) {
    manage.execute(
        new ManageRecruiterTemplatesCommand.Create(
            caller(principal), name, displayName, primary, secondary, footer));
    return REDIRECT;
  }

  @PostMapping(ROUTE + "/{id}")
  String update(
      Principal principal,
      @PathVariable("id") String id,
      @RequestParam(name = "name", required = false) String name,
      @RequestParam(name = "displayName", required = false) String displayName,
      @RequestParam(name = "primaryColor", required = false) String primary,
      @RequestParam(name = "secondaryColor", required = false) String secondary,
      @RequestParam(name = "footer", required = false) String footer,
      @RequestParam(name = "version", required = false, defaultValue = "0") long version) {
    manage.execute(
        new ManageRecruiterTemplatesCommand.Update(
            caller(principal),
            templateId(id),
            name,
            displayName,
            primary,
            secondary,
            footer,
            version));
    return REDIRECT;
  }

  @PostMapping(ROUTE + "/{id}/delete")
  String delete(Principal principal, @PathVariable("id") String id) {
    manage.execute(new ManageRecruiterTemplatesCommand.Delete(caller(principal), templateId(id)));
    return REDIRECT;
  }

  @PostMapping(ROUTE + "/{id}/logo")
  String setLogo(
      Principal principal,
      @PathVariable("id") String id,
      @RequestParam(name = "file", required = false) MultipartFile file) {
    if (file == null || file.isEmpty()) {
      return REDIRECT + "?error=file";
    }
    manage.execute(
        new ManageRecruiterTemplatesCommand.SetLogo(
            caller(principal), templateId(id), ProfilePhotoController.bytes(file)));
    return REDIRECT;
  }

  @PostMapping(ROUTE + "/{id}/logo/delete")
  String removeLogo(Principal principal, @PathVariable("id") String id) {
    manage.execute(
        new ManageRecruiterTemplatesCommand.RemoveLogo(caller(principal), templateId(id)));
    return REDIRECT;
  }

  @ExceptionHandler(ValidationFailedException.class)
  String invalid(ValidationFailedException failure) {
    boolean full = failure.violations().stream().anyMatch(v -> "TOO_MANY".equals(v.code()));
    return REDIRECT + "?error=" + (full ? "full" : "invalid");
  }

  @ExceptionHandler(StaleStateException.class)
  String stale() {
    return REDIRECT + "?error=stale";
  }

  @ExceptionHandler(FileRejectedException.class)
  String rejected() {
    return REDIRECT + "?error=logo";
  }

  // Solo códigos conocidos, con texto propio: nada de lo que llega en la URL se refleja.
  private static String message(String code) {
    if (code == null) {
      return null;
    }
    return switch (code) {
      case "invalid" -> "Revisa los datos: nombre obligatorio y colores como #RRGGBB.";
      case "full" -> "Ya tienes 10 plantillas: borra una para crear otra.";
      case "stale" -> "Otra edición se guardó antes. Mostramos lo último; repite tu cambio.";
      case "logo" -> "El logo no se aceptó: usa un PNG o JPEG de hasta 2 MB.";
      case "file" -> "Elige una imagen antes de subirla.";
      default -> null;
    };
  }
}
