package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.job.application.usecase.listsavedjobsearches.ListSavedJobSearchesUseCase;
import com.usac.jobseeker.job.application.usecase.managesavedjobsearches.ManageSavedJobSearchesCommand;
import com.usac.jobseeker.job.application.usecase.managesavedjobsearches.ManageSavedJobSearchesUseCase;
import com.usac.jobseeker.job.domain.model.SavedJobSearch;
import com.usac.jobseeker.job.domain.model.SearchAlertFrequency;
import com.usac.jobseeker.job.domain.model.WorkModality;
import java.security.Principal;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Mis búsquedas guardadas con alerta (REQ-C-02). Formularios normales con redirección: la lista se
 * vuelve a leer completa. Un error viaja como un código fijo en la URL y la pantalla lo traduce a
 * su propio texto, nunca refleja lo que llegó. Detrás de la bandera `saved-search-alerts`.
 */
@Controller
public class SavedJobSearchScreenController {

  private static final String PAGE = "/app/jobs/searches";
  private static final String REDIRECT = "redirect:";

  private final ManageSavedJobSearchesUseCase manage;
  private final ListSavedJobSearchesUseCase list;

  public SavedJobSearchScreenController(
      ManageSavedJobSearchesUseCase manage, ListSavedJobSearchesUseCase list) {
    this.manage = manage;
    this.list = list;
  }

  /** Una búsqueda como se muestra. */
  public record Row(UUID id, String what, String frequency, String since) {}

  @GetMapping(PAGE)
  String searches(
      Principal principal,
      @RequestParam(name = "error", required = false) String error,
      Model model) {
    model.addAttribute(
        "searches",
        list.execute(caller(principal)).stream().map(SavedJobSearchScreenController::row).toList());
    model.addAttribute(
        "modalities",
        java.util.Arrays.stream(WorkModality.values())
            .map(m -> java.util.Map.entry(m.name(), JobLabels.modality(m)))
            .toList());
    model.addAttribute("error", errorMessage(error));
    return "job/saved-searches";
  }

  @PostMapping(PAGE)
  String save(
      Principal principal,
      @RequestParam(name = "text", required = false) String text,
      @RequestParam(name = "modality", required = false) String modality,
      @RequestParam(name = "country", required = false) String country,
      @RequestParam(name = "frequency", required = false) String frequency) {
    try {
      manage.execute(
          new ManageSavedJobSearchesCommand.Add(
              caller(principal),
              text,
              option(modality, WorkModality.class),
              country,
              option(frequency, SearchAlertFrequency.class)));
    } catch (ValidationFailedException refused) {
      boolean full = refused.violations().stream().anyMatch(v -> "TOO_MANY".equals(v.code()));
      return REDIRECT + PAGE + "?error=" + (full ? "full" : "invalid");
    }
    return REDIRECT + PAGE;
  }

  @PostMapping(PAGE + "/{id}/delete")
  String remove(Principal principal, @PathVariable("id") String id) {
    manage.execute(new ManageSavedJobSearchesCommand.Remove(caller(principal), uuid(id)));
    return REDIRECT + PAGE;
  }

  // Solo dos códigos conocidos, con texto propio: nada de lo que llega en la URL se refleja.
  private static String errorMessage(String code) {
    if (code == null) {
      return null;
    }
    return switch (code) {
      case "invalid" -> "Escribe algo que buscar, o elige una modalidad o un país de dos letras.";
      case "full" -> "Ya tienes 10 búsquedas guardadas: quita una para guardar otra.";
      default -> null;
    };
  }

  private static Row row(SavedJobSearch s) {
    StringBuilder what = new StringBuilder();
    if (s.text() != null) {
      what.append('«').append(s.text()).append('»');
    }
    if (s.modality() != null) {
      what.append(what.isEmpty() ? "" : " · ").append(JobLabels.modality(s.modality()));
    }
    if (s.country() != null) {
      what.append(what.isEmpty() ? "" : " · ").append(s.country());
    }
    return new Row(
        s.id(),
        what.toString(),
        s.frequency() == SearchAlertFrequency.DAILY ? "Cada día" : "Cada semana",
        s.lastCheckedAt().toString().substring(0, 10));
  }

  private static <E extends Enum<E>> E option(String raw, Class<E> type) {
    try {
      return raw == null || raw.isBlank()
          ? null
          : Enum.valueOf(type, raw.strip().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException _) {
      return null;
    }
  }

  private static AccountId caller(Principal principal) {
    return new AccountId(UUID.fromString(principal.getName()));
  }

  private static UUID uuid(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException _) {
      throw new NotFoundException();
    }
  }
}
