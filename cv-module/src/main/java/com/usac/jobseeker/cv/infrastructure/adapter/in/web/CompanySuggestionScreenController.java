package com.usac.jobseeker.cv.infrastructure.adapter.in.web;

import com.usac.jobseeker.auth.application.usecase.suggestcompanynames.SuggestCompanyNamesUseCase;
import java.util.stream.Stream;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Las opciones que ofrece el formulario de experiencia mientras se escribe la empresa (ADR-0035
 * D4). Elegir una es escribir su nombre registrado: el enlace lo sigue calculando el sistema.
 */
@Controller
public class CompanySuggestionScreenController {

  private final SuggestCompanyNamesUseCase companies;

  public CompanySuggestionScreenController(SuggestCompanyNamesUseCase companies) {
    this.companies = companies;
  }

  @GetMapping("/app/profile/company-suggestions")
  String suggestions(
      @RequestParam(name = "company", required = false) String company,
      @RequestParam(name = "clientCompany", required = false) String client,
      Model model) {
    String typed =
        Stream.of(company, client).filter(t -> t != null && !t.isBlank()).findFirst().orElse("");
    model.addAttribute("companies", companies.execute(typed));
    return "cv/company-suggestions :: options";
  }
}
