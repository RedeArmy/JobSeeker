package com.usac.jobseeker.ats.infrastructure.adapter.in.web;

import static com.usac.jobseeker.common.infrastructure.web.RequestInputs.caller;
import static com.usac.jobseeker.common.infrastructure.web.RequestInputs.uuidOrNotFound;

import com.usac.jobseeker.ats.application.usecase.generatebrandedcv.GenerateBrandedCvQuery;
import com.usac.jobseeker.ats.application.usecase.generatebrandedcv.GenerateBrandedCvUseCase;
import com.usac.jobseeker.ats.application.usecase.listbrandedcvtemplates.ListBrandedCvTemplatesUseCase;
import java.security.Principal;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * El formulario del CV de marca en el detalle de una postulación (BR-CVGEN-04). El formulario es un
 * fragmento que el detalle pide aparte: con la bandera apagada, sin plantillas o sin acceso
 * responde `404` y el detalle no muestra nada. Generar es una navegación normal que descarga el
 * PDF; la casilla de contacto nace sin marcar.
 */
@Controller
public class BrandedCvScreenController {

  private static final String BASE = "/app/pipeline/applications/{id}/branded-cv";

  private final GenerateBrandedCvUseCase generator;
  private final ListBrandedCvTemplatesUseCase templates;

  public BrandedCvScreenController(
      GenerateBrandedCvUseCase generate, ListBrandedCvTemplatesUseCase templates) {
    this.generator = generate;
    this.templates = templates;
  }

  @GetMapping(BASE)
  String form(Principal principal, @PathVariable("id") String id, Model model) {
    var offered = templates.execute(caller(principal), uuidOrNotFound(id));
    // Sin plantillas no hay nada que ofrecer: el enlace a crearlas lo da el inicio.
    model.addAttribute("applicationId", id);
    model.addAttribute("templates", offered);
    return "ats/branded-cv :: form";
  }

  @PostMapping(BASE)
  ResponseEntity<byte[]> generate(
      Principal principal,
      @PathVariable("id") String id,
      @RequestParam(name = "templateId", required = false) String templateId,
      @RequestParam(name = "includeContact", required = false, defaultValue = "false")
          boolean includeContact) {
    return BrandedCvController.pdf(
        generator.execute(
            new GenerateBrandedCvQuery(
                caller(principal),
                uuidOrNotFound(id),
                uuidOrNotFound(templateId),
                includeContact)));
  }
}
