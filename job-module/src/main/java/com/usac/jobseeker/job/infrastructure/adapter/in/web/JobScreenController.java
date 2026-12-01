package com.usac.jobseeker.job.infrastructure.adapter.in.web;

import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.caller;
import static com.usac.jobseeker.job.infrastructure.adapter.in.web.WebInputs.postingId;

import com.usac.jobseeker.common.domain.error.ForbiddenCapabilityException;
import com.usac.jobseeker.common.domain.error.NotFoundException;
import com.usac.jobseeker.common.domain.error.ValidationFailedException;
import com.usac.jobseeker.job.application.support.JobPostingView;
import com.usac.jobseeker.job.application.usecase.getjobposting.GetJobPostingQuery;
import com.usac.jobseeker.job.application.usecase.getjobposting.GetJobPostingUseCase;
import com.usac.jobseeker.job.application.usecase.listjobpostings.JobPostingPage;
import com.usac.jobseeker.job.application.usecase.listjobpostings.ListJobPostingsQuery;
import com.usac.jobseeker.job.application.usecase.listjobpostings.ListJobPostingsUseCase;
import com.usac.jobseeker.job.application.usecase.searchjobpostings.SearchJobPostingsQuery;
import com.usac.jobseeker.job.application.usecase.searchjobpostings.SearchJobPostingsResult;
import com.usac.jobseeker.job.application.usecase.searchjobpostings.SearchJobPostingsUseCase;
import com.usac.jobseeker.job.domain.model.JobPosting;
import com.usac.jobseeker.job.domain.model.JobStatus;
import com.usac.jobseeker.job.domain.model.SalaryPeriod;
import com.usac.jobseeker.job.domain.model.WorkModality;
import java.math.BigDecimal;
import java.security.Principal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Las pantallas de vacantes (Thymeleaf + HTMX, ADR-0005; TDD de job §10.3): el listado general del
 * candidato, el listado propio del reclutador y el detalle. Son lecturas con los mismos casos de
 * uso que la API; postular lo resuelve `tracker`, que llama a `ats`: este módulo solo pinta el
 * formulario con una clave de idempotencia nueva, para que un doble clic no cree dos postulaciones.
 */
@Controller
public class JobScreenController {

  private static final String ID = "id";
  private static final String PAGE = "page";
  private static final String JOBS = "jobs";
  private static final String TOTAL = "total";
  private static final String SEARCHING = "searching";
  private static final int PAGE_SIZE = 20;
  // Un límite que mantiene el desplazamiento muy por debajo de lo que desborda un `int`.
  private static final int MAX_PAGE = 10_000;

  private final ListJobPostingsUseCase list;
  private final GetJobPostingUseCase get;
  private final SearchJobPostingsUseCase search;
  private final Supplier<UUID> keys;

  // Con dos constructores Spring no elige solo: este es el suyo; el otro fija las claves en
  // pruebas.
  @Autowired
  public JobScreenController(
      ListJobPostingsUseCase list, GetJobPostingUseCase get, SearchJobPostingsUseCase search) {
    this(list, get, search, UUID::randomUUID);
  }

  JobScreenController(
      ListJobPostingsUseCase list,
      GetJobPostingUseCase get,
      SearchJobPostingsUseCase search,
      Supplier<UUID> keys) {
    this.list = list;
    this.get = get;
    this.search = search;
    this.keys = keys;
  }

  /** Lo escrito en el formulario de búsqueda; un campo vacío no filtra. */
  record SearchForm(
      String q,
      WorkModality modality,
      String country,
      BigDecimal salaryMin,
      String salaryCurrency,
      SalaryPeriod salaryPeriod,
      Boolean onlyOpen) {

    // La moneda y el periodo solos no filtran: solo cuentan junto a un importe.
    boolean active() {
      return hasText(q)
          || modality != null
          || hasText(country)
          || salaryMin != null
          || Boolean.TRUE.equals(onlyOpen);
    }

    private static boolean hasText(String value) {
      return value != null && !value.isBlank();
    }

    // El enlace a otra página repite la búsqueda; los valores van codificados.
    String link(int page) {
      return UriComponentsBuilder.fromPath("/app/jobs")
          .queryParamIfPresent("q", Optional.ofNullable(q).filter(SearchForm::hasText))
          .queryParamIfPresent("modality", Optional.ofNullable(modality))
          .queryParamIfPresent("country", Optional.ofNullable(country).filter(SearchForm::hasText))
          .queryParamIfPresent("salaryMin", Optional.ofNullable(salaryMin))
          .queryParamIfPresent(
              "salaryCurrency", Optional.ofNullable(salaryCurrency).filter(SearchForm::hasText))
          .queryParamIfPresent("salaryPeriod", Optional.ofNullable(salaryPeriod))
          .queryParamIfPresent("onlyOpen", Optional.ofNullable(onlyOpen))
          .queryParam(PAGE, page)
          .encode()
          .toUriString();
    }
  }

  @GetMapping("/app/jobs")
  String open(
      Principal principal,
      @RequestParam(name = PAGE, required = false) String page,
      @ModelAttribute("form") SearchForm form,
      Model model) {
    searchForm(model);
    if (!form.active()) {
      fillPage(model, principal, ListJobPostingsQuery.Scope.OPEN, page);
    } else {
      fillResults(model, principal, form, pageNumber(page));
    }
    return "job/postings";
  }

  // La ruta literal gana a `/app/jobs/{id}`: Spring prefiere el patrón más específico.
  @GetMapping("/app/jobs/mine")
  String mine(
      Principal principal, @RequestParam(name = PAGE, required = false) String page, Model model) {
    fillPage(model, principal, ListJobPostingsQuery.Scope.MINE, page);
    return "job/mine";
  }

  // La ruta literal gana a `/app/jobs/{id}`. Quien no puede publicar no llega a escribir en vano:
  // el listado propio exige la capacidad.
  @GetMapping("/app/jobs/new")
  String createForm(Principal principal, Model model) {
    list.execute(
        new ListJobPostingsQuery(caller(principal), ListJobPostingsQuery.Scope.MINE, 0, 1));
    JobManagementScreenController.options(model);
    return "job/new";
  }

  @GetMapping("/app/jobs/{id}")
  String posting(Principal principal, @PathVariable(ID) String id, Model model) {
    JobPostingView view = get.execute(new GetJobPostingQuery(caller(principal), postingId(id)));
    JobPosting p = view.posting();
    boolean owner = view.ownedByViewer();
    model.addAttribute("job", Detail.of(p, owner));
    model.addAttribute(
        "requirements", view.requirements().stream().map(JobLabels::requirement).toList());
    // BR-JOB-10 y BR-ACCT-05: solo se ofrece postular si la vacante recibe y no es propia; `ats`
    // lo vuelve a comprobar al enviar, porque entre pintar y enviar puede cambiar.
    if (!owner && p.status() == JobStatus.PUBLISHED && p.acceptingApplications()) {
      model.addAttribute("applyKey", keys.get().toString());
    }
    return "job/posting";
  }

  // ---- errores: HTML en vez del sobre JSON de la API ----

  /** 404: no existe, está eliminada o no es visible para quien la pide; no se distingue. */
  @ExceptionHandler(NotFoundException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  String notFound() {
    return "job/not-found";
  }

  @ExceptionHandler(ForbiddenCapabilityException.class)
  @ResponseStatus(HttpStatus.FORBIDDEN)
  String forbidden() {
    return "job/forbidden";
  }

  /** Un filtro que no se puede usar: se explica sobre el mismo formulario. */
  @ExceptionHandler(ValidationFailedException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String invalidSearch(ValidationFailedException failure, Model model) {
    return rejectedSearch(model, JobMessages.describe(failure.violations()));
  }

  @ExceptionHandler(BindException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  String unreadableSearch(Model model) {
    return rejectedSearch(model, List.of("Revisa los filtros de la búsqueda."));
  }

  // ---- auxiliares ----

  private static void searchForm(Model model) {
    JobManagementScreenController.options(model);
  }

  private static String rejectedSearch(Model model, List<String> errors) {
    searchForm(model);
    model.addAttribute("errors", errors);
    model.addAttribute(JOBS, List.of());
    model.addAttribute(TOTAL, 0L);
    model.addAttribute(SEARCHING, true);
    return "job/postings";
  }

  private void fillResults(Model model, Principal principal, SearchForm form, int page) {
    SearchJobPostingsResult result =
        search.execute(
            new SearchJobPostingsQuery(
                caller(principal),
                form.q(),
                form.modality(),
                form.country(),
                form.salaryMin(),
                form.salaryCurrency(),
                form.salaryPeriod(),
                Boolean.TRUE.equals(form.onlyOpen()),
                page,
                PAGE_SIZE));
    long total = result.page().totalElements();
    model.addAttribute(JOBS, result.page().content().stream().map(Row::of).toList());
    model.addAttribute(TOTAL, total);
    model.addAttribute(SEARCHING, true);
    model.addAttribute("previousLink", page > 0 ? form.link(page - 1) : null);
    model.addAttribute(
        "nextLink", (long) (page + 1) * PAGE_SIZE < total ? form.link(page + 1) : null);
  }

  private void fillPage(
      Model model, Principal principal, ListJobPostingsQuery.Scope scope, String raw) {
    int page = pageNumber(raw);
    JobPostingPage result =
        list.execute(new ListJobPostingsQuery(caller(principal), scope, page, PAGE_SIZE));
    model.addAttribute(JOBS, result.content().stream().map(Row::of).toList());
    model.addAttribute(TOTAL, result.totalElements());
    model.addAttribute(PAGE, page);
    model.addAttribute("previous", page > 0 ? page - 1 : null);
    model.addAttribute(
        "next", (long) (page + 1) * PAGE_SIZE < result.totalElements() ? page + 1 : null);
    if (scope == ListJobPostingsQuery.Scope.OPEN) {
      model.addAttribute("previousLink", page > 0 ? "/app/jobs?page=" + (page - 1) : null);
      model.addAttribute(
          "nextLink",
          (long) (page + 1) * PAGE_SIZE < result.totalElements()
              ? "/app/jobs?page=" + (page + 1)
              : null);
    }
  }

  // Una página que no se puede leer, o negativa, es la primera: es un enlace, no un formulario.
  private static int pageNumber(String raw) {
    if (raw == null) {
      return 0;
    }
    try {
      return Math.clamp(Integer.parseInt(raw.strip()), 0, MAX_PAGE);
    } catch (NumberFormatException _) {
      return 0;
    }
  }

  // BR-JOB-10: la pausa solo tiene efecto con la vacante publicada; cerrada, lo que cuenta es el
  // cierre, aunque la marca de pausa siga guardada.
  private static boolean isPaused(JobPosting p) {
    return p.status() == JobStatus.PUBLISHED && !p.acceptingApplications();
  }

  /** Una fila de un listado. */
  record Row(
      UUID id,
      String title,
      String status,
      boolean closed,
      boolean draft,
      String modality,
      String country,
      String salary,
      boolean paused,
      String publishedOn) {

    static Row of(JobPosting p) {
      return new Row(
          p.id().value(),
          p.details().title(),
          JobLabels.status(p.status()),
          p.status() == JobStatus.CLOSED,
          p.status() == JobStatus.DRAFT,
          JobLabels.modality(p.details().modality()),
          p.details().country(),
          JobLabels.salary(p.details().salary()),
          isPaused(p),
          JobLabels.day(p.publishedAt()));
    }
  }

  /** El detalle de una vacante, ya con etiquetas. */
  record Detail(
      UUID id,
      String title,
      String description,
      String status,
      boolean closed,
      boolean published,
      String modality,
      String country,
      String salary,
      boolean paused,
      String publishedOn,
      boolean owner) {

    static Detail of(JobPosting p, boolean owner) {
      return new Detail(
          p.id().value(),
          p.details().title(),
          p.details().description(),
          JobLabels.status(p.status()),
          p.status() == JobStatus.CLOSED,
          p.status() == JobStatus.PUBLISHED,
          JobLabels.modality(p.details().modality()),
          p.details().country(),
          JobLabels.salary(p.details().salary()),
          isPaused(p),
          JobLabels.day(p.publishedAt()),
          owner);
    }
  }
}
