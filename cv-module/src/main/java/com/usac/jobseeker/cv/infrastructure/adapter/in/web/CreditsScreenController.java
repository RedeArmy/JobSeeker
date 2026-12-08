package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import com.usac.jobseeker.cv.application.usecase.getskilltaxonomyversion.GetSkillTaxonomyVersionUseCase;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * La página de créditos, pública como la portada (ADR-0019, control D1): la licencia de ESCO exige
 * atribuir la clasificación e indicar que JobSeeker usa una versión modificada.
 */
@Controller
public class CreditsScreenController {

  private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

  private final GetSkillTaxonomyVersionUseCase taxonomy;

  public CreditsScreenController(GetSkillTaxonomyVersionUseCase taxonomy) {
    this.taxonomy = taxonomy;
  }

  @GetMapping("/creditos")
  String credits(Model model) {
    taxonomy
        .execute()
        .ifPresent(
            v -> {
              model.addAttribute("escoVersion", v.version());
              model.addAttribute(
                  "escoImportedOn", DAY.format(v.importedAt().atZone(ZoneOffset.UTC)));
            });
    return "cv/credits";
  }
}
